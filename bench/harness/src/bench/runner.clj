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
  --concurrency N runs N sessions at once (default 1; recorded in meta.json).
  --merge (with --out) regenerates the combined HTML report over the sibling
  results directories and keeps every model's report.")

(def ^:private value-opts
  #{"--skill" "--agent" "--model" "--label" "--runs" "--temperature" "--top-p"
    "--top-k" "--versions" "--conditions" "--out" "--concurrency"})

(def ^:private flag-opts #{"--dry-run" "--merge"})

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
  "CLI args, rejecting unknown options and unparsable numbers. --env is
  repeatable and peeled out first."
  [args]
  (let [{:keys [values args]} (u/peel-option args "--env")
        {:keys [opts flags]} (u/parse-cli args value-opts flag-opts)]
    {:opts opts
     :flags flags
     :runs (u/opt-long opts "--runs")
     :temperature (u/opt-double opts "--temperature")
     :top-p (u/opt-double opts "--top-p")
     :top-k (u/opt-long opts "--top-k")
     :concurrency (u/opt-long opts "--concurrency")
     :agent-env (u/env-pairs values)}))

(defn- describe-path
  "A path as it reads in meta.json: relative inside the repository, absolute
  outside it, so an --out elsewhere is not a trail of ../.."
  [root path]
  (let [rel (str (fs/relativize root path))]
    (if (str/starts-with? rel "..") (str path) rel)))

(defn -main
  [& args]
  (let [{:keys [opts flags runs temperature top-p top-k concurrency agent-env]}
        (try (parse-args args)
             (catch Exception e
               (binding [*out* *err*]
                 (println usage)
                 (println "bench:run:" (.getMessage e)))
               (System/exit 2)))
        sampling (sampling :top-p top-p :top-k top-k)
        dry-run (contains? flags "--dry-run")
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
        cases (-> (case*/load-all root :skills skill-set) case*/die-on-errors!)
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
        (println "bench:run: no run matches the filters; check --skill, --versions and --conditions"))
      (System/exit 2))
    (let [serial (reduce + (map #(-> % :case :timeout) entries))]
      (println "estimate: at most" serial "seconds serial;"
               (long (Math/ceil (/ (double serial) concurrency)))
               "seconds at concurrency" concurrency))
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
    (let [results (if out (fs/path root out) (u/results-dir root))
          tmp (u/temp-dir "bench-run.")
          state (atom {:hashes {}})
          head (git-commit root)
          dirty (dirty? root)]
      (when-not (replaceable-results? (u/results-dir root) results)
        (binding [*out* *err*]
          (println "bench:run: refusing to replace" (str results)
                   "- it is neither empty nor a results directory"))
        (System/exit 2))
      (fs/delete-tree results)
      (fs/create-dirs results)
      (let [total (count entries)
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
        (run-matrix entries concurrency run-one))
      (u/json-write (fs/path results "meta.json")
                    (cond-> {:agent agent
                             :agent-version (adapter-version root agent)
                             :model model
                             :results (describe-path root results)
                             :top-p (:top-p sampling)
                             :top-k (:top-k sampling)
                             :agent-env (vec (sort (keys agent-env)))
                             :concurrency concurrency
                             :harness-commit head
                             :dirty dirty
                             :fixture-hashes (:hashes @state)
                             :matrix (mapv (fn [e] {:case (:name (:case e))
                                                    :version (or (:version e) "default")
                                                    :condition (:name (:condition e))
                                                    :run (:run e)
                                                    :temperature (double (:temperature (:case e)))})
                                           entries)
                             :at (str (java.time.Instant/now))}
                      (not (str/blank? label)) (assoc :label label)))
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
      (System/exit 0))))
