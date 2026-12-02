(ns bench.runner
  "Execute the matrix: one fresh fixture copy and one fresh session per
  run, no state carries over. The agent works in a temp directory outside
  the repository (an ancestor .agents/skills/ would leak into the control
  arm); bench/results/ keeps the artifacts only. bench:run replaces the
  whole results directory unless --out; --merge then combines the sibling
  per-model reports without deleting any of them. Runs are sequential by
  default; --concurrency N is recorded in meta.json as part of the
  experiment."
  (:require [babashka.fs :as fs]
            [bench.case :as case*]
            [bench.report :as report]
            [bench.scoring :as scoring]
            [bench.util :as u]
            [clojure.string :as str])
  (:import [java.util.concurrent Callable Executors]))

(def usage
  "usage: mise run bench:run -- --model <id> [--agent name] [options]

  Options, the adapter contract, and the report layout: bench/readme.md#cli.
  --label NAME overrides the report name of the model (for example
  `local/qwen3.8-27b`); meta.json records it as :label.
  --env KEY=VALUE (repeatable) passes a variable to the adapter session; the
  harness reads no configuration from the ambient environment.
  --case NAME (repeatable or CSV) narrows the matrix to those case names,
  next to --skill, --versions, and --conditions.
  --rerun writes into an existing results directory instead of replacing it:
  the selected cells are run again, every other cell stays as it is, and
  meta.json records the rerun under :reruns.
  --concurrency N runs N sessions at once (default 1; recorded in meta.json).
  --merge (with --out) regenerates the combined HTML report over the sibling
  results directories and keeps every model's report.")

(def ^:private value-opts
  #{"--skill" "--agent" "--model" "--label" "--runs" "--temperature" "--top-p"
    "--top-k" "--versions" "--conditions" "--out" "--concurrency"})

(def ^:private flag-opts #{"--dry-run" "--merge" "--rerun"})

(defn sampling
  "The sampling parameters of this run: the CLI overrides on top of the
  defaults in bench.util. Recorded in meta.json, so the file states what was
  sent instead of what the environment happened to hold."
  [& {:keys [top-p top-k]}]
  (cond-> u/sampling-defaults
    top-p (assoc :top-p top-p)
    top-k (assoc :top-k top-k)))

(defn overrides-error
  "A CLI override is applied after the case validation, so the two values the
  matrix depends on are checked here: `--runs 0` must not silently select
  nothing, and a negative temperature is not a run mode."
  [runs temperature]
  (cond
    (and runs (not (pos-int? runs))) "--runs must be a positive integer"
    (and temperature (neg? temperature)) "--temperature must be >= 0"
    :else nil))

(defn merge-error
  "A merge needs per-model results directories, which only --out keeps."
  [merge? out]
  (when (and merge? (str/blank? out))
    "--merge needs --out so each model keeps its own results directory"))

(defn concurrency-error
  "How many sessions may run at once? nil means the sequential default."
  [n]
  (when (and n (not (pos-int? n)))
    "--concurrency must be a positive integer"))

(defn matrix-entries
  "The product of case versions, conditions, and runs."
  [cases version-set cond-set]
  (for [c cases
        v (case*/versions-of c)
        :when (or (nil? version-set) (contains? version-set (or v "default")))
        cond (:conditions c)
        :when (or (nil? cond-set) (contains? cond-set (:name cond)))
        n (range 1 (inc (:runs c)))]
    {:case c :version v :condition cond :run n}))

(defn entry-cell
  "The unit a rerun replaces: case, version, condition. Never an individual
  run: replacing only the failed attempts would make the cell a sample chosen
  by outcome."
  [entry]
  [(:name (:case entry)) (or (:version entry) "default") (:name (:condition entry))])

(defn- stored-cell [entry]
  [(:case entry) (or (:version entry) "default") (:condition entry)])

(defn selected-cells [entries]
  (set (map entry-cell entries)))

(defn cell-label [cell]
  (str/join "/" cell))

(defn matrix-record [entry]
  {:case (:name (:case entry))
   :version (or (:version entry) "default")
   :condition (:name (:condition entry))
   :run (:run entry)
   :temperature (double (:temperature (:case entry)))})

(defn matrix-records [entries]
  (mapv matrix-record entries))

(defn merge-matrix
  "The stored matrix with the selected cells replaced by the new entries.
  Every cell outside the selection keeps its stored record and the stored
  order; a selected cell takes the place of its first stored entry."
  [stored entries]
  (let [selected (selected-cells entries)
        records (matrix-records entries)
        by-cell (group-by (fn [e] [(:case e) (:version e) (:condition e)]) records)
        stored-cells (set (map stored-cell stored))
        extra (remove #(contains? stored-cells (stored-cell %)) records)]
    (loop [stored (seq stored) seen #{} out []]
      (if-let [entry (first stored)]
        (let [cell (stored-cell entry)]
          (if (contains? selected cell)
            (if (contains? seen cell)
              (recur (rest stored) seen out)
              (recur (rest stored) (conj seen cell)
                     (into out (get by-cell cell))))
            (recur (rest stored) seen (conj out entry))))
        (vec (concat out extra))))))

(defn rerun-target-error
  "A rerun needs an existing, non-empty results directory with meta.json:
  there is no experiment to extend otherwise."
  [dir]
  (cond
    (not (fs/exists? dir))
    (str "rerun target " dir " does not exist")

    (not (fs/directory? dir))
    (str "rerun target " dir " is not a directory")

    (empty? (fs/list-dir dir))
    (str "rerun target " dir " is empty")

    (not (fs/exists? (fs/path dir "meta.json")))
    (str "rerun target " dir " has no meta.json; it is not a results directory")

    :else nil))

(defn rerun-identity-error
  "The flags that must equal the stored experiment. A nil :model is allowed
  for --dry-run; a real run requires it before the first result is written."
  [{:keys [model agent label sampling concurrency]} stored]
  (let [checks (concat
                (when model [[:model model]])
                (when agent [[:agent agent]])
                [[:top-p (:top-p sampling)]
                 [:top-k (:top-k sampling)]
                 [:concurrency concurrency]])
        mismatch (some (fn [[k v]]
                         (when (not= v (get stored k))
                           (str "--" (name k) " " (pr-str v)
                                " differs from the stored experiment ("
                                (pr-str (get stored k)) ")")))
                       checks)]
    (or mismatch
        (when (and (not (str/blank? label)) (not= label (:label stored)))
          (str "--label " (pr-str label)
               " differs from the stored experiment ("
               (pr-str (:label stored)) ")")))))

(defn rerun-selection-error
  "Every selected cell must exist in the stored matrix with the same run
  numbers and temperature. A changed sample size or mode is a new experiment,
  not a retry."
  [stored entries]
  (let [by-cell (group-by stored-cell stored)
        selected (group-by entry-cell entries)]
    (cond
      (empty? entries)
      "no run matches the filters; nothing to rerun"

      :else
      (or (some (fn [cell]
                  (when-not (contains? by-cell cell)
                    (str "selected cell " (cell-label cell)
                         " is not in the stored matrix")))
                (sort (keys selected)))
          (some (fn [[cell es]]
                  (let [old (get by-cell cell)
                        old-runs (set (map :run old))
                        new-runs (set (map :run es))
                        old-temps (set (map #(double (:temperature %)) old))
                        new-temp (double (:temperature (:case (first es))))]
                    (cond
                      (not= old-runs new-runs)
                      (str "cell " (cell-label cell) " has runs "
                           (pr-str (sort new-runs)) " but the stored matrix has "
                           (pr-str (sort old-runs))
                           "; a rerun replaces the whole cell, not a different sample size")

                      (not= old-temps #{new-temp})
                      (str "cell " (cell-label cell) " runs at temperature "
                           new-temp " but the stored matrix has "
                           (pr-str (sort old-temps))
                           "; a changed mode is a new experiment"))))
                (sort-by key selected))))))

(defn current-fixture-hashes
  "Hash the selected case/version fixtures exactly as a run materializes
  them: {{version}} substituted, solution overlays excluded."
  [entries]
  (let [tmp (u/temp-dir "bench-rerun-hash.")]
    (try
      (reduce
       (fn [acc [i [case version]]]
         (let [dest (fs/path tmp (str "fixture-" i))
               key (str (:name case) "/" (or version "default"))]
           (fs/create-dirs dest)
           (case*/materialize case version dest)
           (assoc acc key (u/tree-hash dest))))
       {}
       (map-indexed vector (distinct (map (juxt :case :version) entries))))
      (finally
        (fs/delete-tree tmp)))))

(defn rerun-fixture-error
  "The fixture of every selected cell must hash to the stored value. A changed
  prompt fixture is a different experiment."
  [stored-hashes current-hashes entries]
  (let [stored-hash (fn [key]
                      ;; JSON object keys come back as keywords from
                      ;; cheshire, so a written \"case/version\" needs both.
                      (or (get stored-hashes key)
                          (get stored-hashes (keyword key))))]
    (some (fn [[case version]]
            (let [key (str (:name case) "/" (or version "default"))
                  old (stored-hash key)
                  new (get current-hashes key)]
              (cond
                (nil? old)
                (str "stored meta has no fixture hash for " key
                     "; cannot verify that the rerun measures the same fixture")

                (not= old new)
                (str "fixture changed for " key "; a rerun must measure the same fixture"))))
          (distinct (map (juxt :case :version) entries)))))

(defn rerun-record
  "The :reruns entry: what was rerun, when, on which harness revision, and
  the fixture hashes of the replaced cells."
  [{:keys [entries at harness-commit dirty agent-version hashes]}]
  (let [cells (->> entries selected-cells sort vec)
        by-case (group-by #(-> % :case :name) entries)
        runs (into (sorted-map)
                   (for [[case-name es] by-case]
                     [case-name (count (distinct (map :run es)))]))
        fixture-keys (->> cells
                          (map (fn [[case-name version]] (str case-name "/" version)))
                          distinct
                          sort
                          vec)]
    {:at at
     :harness-commit harness-commit
     :dirty dirty
     :agent-version agent-version
     :selector {:cases (->> cells (map first) distinct sort vec)
                :versions (->> cells (map second) distinct sort vec)
                :conditions (->> cells (map #(nth % 2)) distinct sort vec)
                :runs runs}
     :cells (mapv (fn [[case-name version condition]]
                    {:case case-name :version version :condition condition})
                  cells)
     :fixture-hashes (select-keys hashes fixture-keys)}))

(defn rerun-meta
  "The stored meta with the selected cells replaced and the rerun appended.
  The original experiment fields and :at stay; the rerun carries its own
  revision and timestamps."
  [stored entries rerun]
  (-> stored
      (assoc :matrix (merge-matrix (:matrix stored) entries))
      (update :reruns (fnil conj []) (rerun-record (assoc rerun :entries entries)))))

(defn delete-selected-cells!
  "Remove only the run directories of the selected cells. Every run outside
  the selection stays byte-identical."
  [results entries]
  (doseq [[case-name version condition] (sort (selected-cells entries))]
    (let [dir (fs/path results "runs" case-name version condition)]
      (when (fs/exists? dir)
        (fs/delete-tree dir)))))

(defn- run-matrix
  "Run every entry, at most concurrency sessions at once, and call f with the
  matrix index and the entry. Sequential at concurrency 1."
  [entries concurrency f]
  (if (= 1 concurrency)
    (doseq [[i entry] (map-indexed vector entries)]
      (f i entry))
    (let [pool (Executors/newFixedThreadPool (int concurrency))]
      (try
        (let [futures (mapv (fn [[i entry]]
                              (.submit pool ^Callable (fn [] (f i entry))))
                            (map-indexed vector entries))]
          (doseq [fut futures] (.get fut)))
        (finally
          (.shutdown pool))))))

(defn rerun!
  "Replace the selected cells: delete their run directories, then run the
  entries. run-one is (fn [index entry]) and writes one run."
  [results entries concurrency run-one]
  (delete-selected-cells! results entries)
  (run-matrix entries concurrency run-one))

(defn- diff-patch
  "Unified diff pristine → work with stable paths and no timestamps.
  .cpcache is the Clojure CLI's own cache, not agent work."
  [pristine work]
  (let [r (u/run-cmd ["diff" "-ruN" "-x" ".cpcache" "-x" "target" "-x" ".git"
                      (str pristine) (str work)] {})
        clean #(-> % (str/replace (str pristine) "a") (str/replace (str work) "b"))]
    (if (<= (:exit r) 1)
      (->> (str/split-lines (:out r ""))
           (map (fn [line]
                  (if (or (str/starts-with? line "---") (str/starts-with? line "+++"))
                    (clean (first (str/split line #"\t" 2)))
                    (clean line))))
           (str/join "\n"))
      (str "diff failed (" (:exit r) "): " (str/trim (:err r))))))

(defn- append-forced-events!
  "The harness, not the adapter, marks forced as loaded: injection
  produces no read call."
  [events root condition]
  (when (case*/forced? condition)
    (doseq [s (:skills condition)]
      (spit (str events)
            (str (u/json-str {:type "skill-read"
                              :path (str (u/skill-dir root s) "/SKILL.md")
                              :forced true})
                 "\n")
            :append true))))

(defn execute-run
  "One run: materialize the fixture, invoke the adapter, score, write the
  artifacts into results-base. Shared by bench:run (real adapters) and
  bench:test (the replay adapter). state collects the fixture hashes for
  meta.json."
  [{:keys [root case version condition run agent model sampling results-base tmp state
           extra-env agent-env]}]
  (let [sample (merge u/sampling-defaults sampling)
        run-dir (fs/path results-base "runs" (:name case) (or version "default")
                         (:name condition) (str run))]
    (fs/create-dirs run-dir)
    (let [work (fs/path tmp "work")
          pristine (fs/path tmp "pristine")]
      (u/clear-dir! work)
      (u/clear-dir! pristine)
      (case*/materialize case version work)
      (case*/materialize case version pristine)
      (when (case*/contains-solution? work)
        (throw (ex-info "materialized run directory contains a solution overlay"
                        {:case (:name case) :version version})))
      (swap! state assoc-in [:hashes (str (:name case) "/" (or version "default"))]
             (u/tree-hash pristine))
      (let [adapter (fs/path (u/agents-dir root) agent)
            transcript (fs/path tmp "transcript.jsonl")
            events (fs/path tmp "events.jsonl")
            env {"BENCH_CWD" (str work)
                 "BENCH_PROMPT" (case*/prompt-for case condition)
                 "BENCH_SKILLS" (str/join ":" (map #(str (u/skill-dir root %)) (:skills condition)))
                 "BENCH_MODEL" (str model)
                 "BENCH_TEMPERATURE" (str (double (:temperature case)))
                 "BENCH_TOP_P" (str (:top-p sample))
                 "BENCH_TOP_K" (str (:top-k sample))
                 "BENCH_TIMEOUT" (str (:timeout case))
                 "BENCH_TRANSCRIPT" (str transcript)
                 "BENCH_EVENTS" (str events)}
            r (u/run-cmd ["sh" (str adapter)]
                         {:dir (str work)
                          :timeout (+ (:timeout case) 30)
                          :env (u/session-env env agent-env extra-env)})
            exit (:exit r)
            outcome (cond (zero? exit) "completed"
                          (= 124 exit) "timeout"
                          :else "error")
            answer (str/trim (:out r ""))]
        (append-forced-events! events root condition)
        (let [score (cond-> (scoring/score case work pristine
                                           {:version version :condition condition :run run
                                            :mode (case*/mode-of case) :outcome outcome
                                            :answer-text answer :events (str events)})
                      (= "error" outcome)
                      (assoc :error {:exit exit :stderr (str/join "\n" (take-last 30 (str/split-lines (:err r))))}))]
          (spit (str (fs/path run-dir "answer.md")) answer)
          (spit (str (fs/path run-dir "transcript.jsonl"))
                (if (fs/exists? transcript) (slurp (str transcript)) ""))
          (spit (str (fs/path run-dir "events.jsonl"))
                (if (fs/exists? events) (slurp (str events)) ""))
          (spit (str (fs/path run-dir "diff.patch")) (diff-patch pristine work))
          (u/json-write (fs/path run-dir "score.json") score)
          {:run-dir (str run-dir) :exit exit :score score})))))

(defn- git-commit [root]
  (str/trim (:out (u/run-cmd ["git" "rev-parse" "HEAD"] {:dir root}))))

(defn dirty?
  "Does the working tree differ from HEAD? The run reads the working tree, so
  a clean commit hash alone does not identify what was measured."
  [root]
  (boolean (seq (str/trim (:out (u/run-cmd ["git" "status" "--porcelain"] {:dir root}))))))

(defn- adapter-version [root agent]
  (let [r (u/run-cmd ["sh" (str (fs/path (u/agents-dir root) agent)) "--version"] {})]
    (when (zero? (:exit r)) (str/trim (:out r)))))

(defn replaceable-results?
  "May bench:run replace this directory? The default results directory, a
  previous results directory, or one that is absent or empty. Never an
  arbitrary path: `--out .` would delete the checkout."
  [default-dir dir]
  (or (= (str default-dir) (str dir))
      (not (fs/exists? dir))
      (and (fs/directory? dir) (empty? (fs/list-dir dir)))
      (fs/exists? (fs/path dir "runs"))
      (fs/exists? (fs/path dir "meta.json"))))

(defn- parse-args
  "CLI args, rejecting unknown options and unparsable numbers. --env and
  --case are repeatable and peeled out first; --case also accepts CSV."
  [args]
  (let [{env-values :values args :args} (u/peel-option args "--env")
        {case-values :values args :args} (u/peel-option args "--case")
        {:keys [opts flags]} (u/parse-cli args value-opts flag-opts)]
    {:opts opts
     :flags flags
     :case-set (when (seq case-values)
                 (->> case-values
                      (mapcat #(str/split % #","))
                      (map str/trim)
                      (remove str/blank?)
                      set))
     :runs (u/opt-long opts "--runs")
     :temperature (u/opt-double opts "--temperature")
     :top-p (u/opt-double opts "--top-p")
     :top-k (u/opt-long opts "--top-k")
     :concurrency (u/opt-long opts "--concurrency")
     :agent-env (u/env-pairs env-values)}))

(defn- describe-path
  "A path as it reads in meta.json: relative inside the repository, absolute
  outside it, so an --out elsewhere is not a trail of ../.."
  [root path]
  (let [rel (str (fs/relativize root path))]
    (if (str/starts-with? rel "..") (str path) rel)))

(defn- exit-usage!
  "A bad invocation: report it on stderr and exit 2 before the results tree is
  touched."
  [message]
  (binding [*out* *err*]
    (println "bench:run:" message))
  (System/exit 2))

(defn- experiment-meta
  "The meta.json of a fresh matrix. Every field describes what was measured;
  a later rerun keeps these fields and appends its own record."
  [{:keys [root results agent agent-version model label sampling agent-env
           concurrency head dirty hashes entries at]}]
  (cond-> {:agent agent
           :agent-version agent-version
           :model model
           :results (describe-path root results)
           :top-p (:top-p sampling)
           :top-k (:top-k sampling)
           :agent-env (vec (sort (keys agent-env)))
           :concurrency concurrency
           :harness-commit head
           :dirty dirty
           :fixture-hashes hashes
           :matrix (matrix-records entries)
           :at at}
    (not (str/blank? label)) (assoc :label label)))

(defn -main
  [& args]
  (let [{:keys [opts flags runs temperature top-p top-k concurrency agent-env case-set]}
        (try (parse-args args)
             (catch Exception e
               (binding [*out* *err*]
                 (println usage)
                 (println "bench:run:" (.getMessage e)))
               (System/exit 2)))
        sampling (sampling :top-p top-p :top-k top-k)
        dry-run (contains? flags "--dry-run")
        rerun? (contains? flags "--rerun")
        merge? (contains? flags "--merge")
        concurrency (or concurrency 1)
        root (u/repo-root)
        agent (or (get opts "--agent") "pi")
        model (get opts "--model")
        label (get opts "--label")
        out (get opts "--out")
        version-set (u/csv-set (get opts "--versions"))
        cond-set (u/csv-set (get opts "--conditions"))
        skill-set (u/csv-set (get opts "--skill"))
        cases (-> (case*/load-all root :skills skill-set :cases case-set)
                  case*/die-on-errors!)
        cases (map #(cond-> % runs (assoc :runs runs)
                            temperature (assoc :temperature temperature)) cases)
        entries (matrix-entries cases version-set cond-set)]
    (when-some [problem (overrides-error runs temperature)]
      (binding [*out* *err*]
        (println "bench:run:" problem))
      (System/exit 2))
    (when-some [problem (concurrency-error concurrency)]
      (binding [*out* *err*]
        (println "bench:run:" problem))
      (System/exit 2))
    (when-some [problem (merge-error merge? out)]
      (binding [*out* *err*]
        (println "bench:run:" problem))
      (System/exit 2))
    (if (empty? cases)
      (do (println "bench:run: no scenarios under" (str (u/scenarios-dir root))) (System/exit 1))
      (println "bench:run:" (count entries) "runs across" (count cases) "case(s),"
               "concurrency" concurrency))
    (doseq [{:keys [case version condition run]} entries]
      (printf "  %-38s %-16s %-8s run %-2d %s\n"
              (str (:skill case) "/" (:name case))
              (or version "default") (:name condition) run
              (case*/mode-of case)))
    (when (empty? entries)
      (binding [*out* *err*]
        (println "bench:run: no run matches the filters; check --skill, --case, --versions and --conditions"))
      (System/exit 2))
    (let [serial (reduce + (map #(-> % :case :timeout) entries))]
      (println "estimate: at most" serial "seconds serial;"
               (long (Math/ceil (/ (double serial) concurrency)))
               "seconds at concurrency" concurrency))
    (let [results (if out (fs/path root out) (u/results-dir root))
          target-problem (when rerun? (rerun-target-error results))
          stored (when (and rerun? (nil? target-problem))
                   (u/json-read (fs/path results "meta.json")))]
      (when rerun?
        (when target-problem (exit-usage! target-problem))
        (when-some [problem (rerun-identity-error
                             {:model model :agent agent :label label
                              :sampling sampling :concurrency concurrency}
                             stored)]
          (exit-usage! problem))
        (when-some [problem (rerun-selection-error (:matrix stored) entries)]
          (exit-usage! problem))
        (when-some [problem (rerun-fixture-error (:fixture-hashes stored)
                                                 (current-fixture-hashes entries)
                                                 entries)]
          (exit-usage! problem))
        (println "bench:run: rerun replaces" (count (selected-cells entries))
                 "cell(s) in" (str results))
        (doseq [cell (sort (selected-cells entries))]
          (println "  replace" (cell-label cell))))
      (when dry-run (System/exit 0))
      (u/require-timeout!)
      (when (str/blank? model)
        (binding [*out* *err*]
          (println "bench:run: --model is required (the adapter-specific model string)"))
        (System/exit 2))
      (let [adapter (fs/path (u/agents-dir root) agent)]
        (when-not (fs/exists? adapter)
          (binding [*out* *err*]
            (println "bench:run: unknown agent" (pr-str agent) "- no adapter at" (str adapter)))
          (System/exit 2)))
      (let [tmp (u/temp-dir "bench-run.")
            state (atom {:hashes {}})
            head (git-commit root)
            dirty (dirty? root)
            agent-version (adapter-version root agent)
            started-at (str (java.time.Instant/now))
            total (count entries)
            done (atom 0)
            print-lock (Object.)
            run-one (fn [i {:keys [case version condition run]}]
                      (let [res (execute-run {:root root :case case :version version
                                              :condition condition :run run
                                              :agent agent :model model
                                              :sampling sampling :agent-env agent-env
                                              :results-base results
                                              :tmp (str (fs/path tmp (str "run-" i)))
                                              :state state})
                            score (:score res)
                            b (:behavior score)
                            behavior (if (nil? b) "—"
                                         (str (count (filter :pass b)) "/" (count b)))]
                        (locking print-lock
                          (swap! done inc)
                          (printf "[%d/%d] %s %s %s run %d → %s; behavior %s; loaded %s\n"
                                  @done total (:name case) (or version "default")
                                  (:name condition) run (:outcome score) behavior
                                  (if (contains? score :skill-loaded)
                                    (if (:skill-loaded score) "yes" "no")
                                    "—"))
                          (flush))))]
        (if rerun?
          (rerun! results entries concurrency run-one)
          (do
            (when-not (replaceable-results? (u/results-dir root) results)
              (binding [*out* *err*]
                (println "bench:run: refusing to replace" (str results)
                         "- it is neither empty nor a results directory"))
              (System/exit 2))
            (fs/delete-tree results)
            (fs/create-dirs results)
            (run-matrix entries concurrency run-one)))
        (let [finished-at (str (java.time.Instant/now))]
          (u/json-write (fs/path results "meta.json")
                        (if rerun?
                          (rerun-meta stored entries {:at started-at
                                                      :harness-commit head
                                                      :dirty dirty
                                                      :agent-version agent-version
                                                      :hashes (:hashes @state)})
                          (experiment-meta {:root root :results results :agent agent
                                            :agent-version agent-version :model model
                                            :label label :sampling sampling
                                            :agent-env agent-env :concurrency concurrency
                                            :head head :dirty dirty
                                            :hashes (:hashes @state) :entries entries
                                            :at finished-at}))))
        (println "bench:run: wrote" (str results) "(" (count entries) "runs)")
        (println "bench:run: report:" (report/write! root results))
        (when merge?
          (let [parent (fs/parent results)
                default (u/results-dir root)
                inside? (or (= (str results) (str default))
                            (str/starts-with? (str results) (str default "/")))
                from-parent (report/expand-dirs [parent])
                dirs (if (some #(= (str %) (str results)) from-parent)
                       from-parent
                       (report/expand-dirs [results]))
                target (if inside? default parent)]
            (println "bench:run: combined report:"
                     (report/write-combined! root dirs target))))
        (fs/delete-tree tmp)
        (System/exit 0)))))
