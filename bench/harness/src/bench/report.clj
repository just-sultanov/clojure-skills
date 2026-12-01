(ns bench.report
  "Aggregate the runs under a results directory into summary.json and
  render report.md: a table per case with the run mode next to every cell,
  per-rule code counts by condition, the representative run's answer and
  diff in a details block, and per skill the trigger rate next to the
  effect so a reader can tell 'the skill caused it' from 'the model would
  have done it anyway'."
  (:require [babashka.fs :as fs]
            [bench.case :as case*]
            [bench.util :as u]
            [bench.version :as version]
            [clojure.string :as str]))

(defn- run-attempts
  "One entry per run under runs/<case>/<version>/<condition>/<n>; anything
  else in a condition directory is not a run and is skipped."
  [results-dir]
  (let [runs (fs/path results-dir "runs")]
    (if-not (fs/exists? runs)
      []
      (for [case-dir (sort-by fs/file-name (filter fs/directory? (fs/list-dir runs)))
            version-dir (sort-by str (filter fs/directory? (fs/list-dir case-dir)))
            cond-dir (sort-by str (filter fs/directory? (fs/list-dir version-dir)))
            entry (sort-by fs/file-name (filter fs/directory? (fs/list-dir cond-dir)))
            :let [name (str (fs/file-name entry))]
            :when (re-matches #"\d+" name)
            :let [score-file (fs/path entry "score.json")
                  answer-file (fs/path entry "answer.md")
                  diff-file (fs/path entry "diff.patch")]]
        {:case (str (fs/file-name case-dir))
         :version (str (fs/file-name version-dir))
         :condition (str (fs/file-name cond-dir))
         :run (Integer/parseInt name)
         :score (when (fs/exists? score-file) (u/json-read score-file))
         :answer (when (fs/exists? answer-file) (slurp (str answer-file)))
         :diff (when (fs/exists? diff-file) (slurp (str diff-file)))}))))

(defn collect
  "Every run under the results directory."
  [results-dir]
  (vec (run-attempts results-dir)))

(defn- behavior-pass? [score]
  (when (some? (:behavior score))
    (boolean (and (seq (:behavior score)) (every? :pass (:behavior score))))))

(defn- clean-code? [score]
  (let [{:keys [use avoid]} (:code score)]
    (and (every? #(not (:violated %)) (vals avoid))
         (every? #(not= "illegal" (:status %)) (vals use)))))

(defn- answer-pass? [score]
  (boolean (get-in score [:answer :pass])))

(defn- files-ok? [score]
  (and (seq (:files score)) (every? :identical (vals (:files score)))))

(defn- gate-measured?
  "Does the run carry the version expectation? Results scored before the key
  existed cannot say whether the gate was met, so they stay out of the
  denominator instead of reading as a miss."
  [score]
  (let [use (get-in score [:code :use])]
    (and (seq use) (every? #(contains? % :met) (vals use)))))

(defn- gate-met?
  "Every :use rule of the run met the version's expectation: the form on a
  version that has it, nothing on a version that does not."
  [score]
  (and (gate-measured? score)
       (every? #(true? (:met %)) (vals (get-in score [:code :use])))))

(defn- gate-exercised?
  "Does the run either reach the minimum of a :use rule or break the gate
  below it? A below-minimum run that leaves the form out only shows what the
  rule expects everywhere; a below-minimum run that uses the form is the
  illegal match the version skill exists to prevent, so it must enter the
  denominator."
  [case-def version score]
  (let [rules (vals (get-in case-def [:code :use]))
        illegal? (some #(= "illegal" (:status %))
                       (vals (get-in score [:code :use])))]
    (and (seq rules)
         (gate-measured? score)
         (or illegal?
             (some #(version/at-least? version (:min-version %)) rules)))))

(defn summarize
  "One summary entry per cell: attempts, completed runs, behavior passes,
  timeouts, per-rule counts over the completed runs, and whether the skill
  was loaded — taken from the events, never from the raw transcript. A
  timed-out run still has a read event, so the skill-loaded count covers
  every attempt; the other evidence counts only completed runs."
  [collected]
  (->> collected
       (group-by (juxt :case :version :condition))
       (sort-by key)
       (mapv (fn [[[case-name version-name condition-name] rs]]
               (let [scores (keep :score rs)
                     completed (filter #(= "completed" (:outcome %)) scores)
                     has-behavior? (some (comp some? :behavior) completed)
                     has-answer? (some (comp some? :answer) completed)
                     has-files? (some (comp seq :files) completed)
                     has-condition? (some (comp some? :condition) scores)
                     use-rules (distinct (mapcat #(keys (get-in % [:code :use])) completed))
                     avoid-rules (distinct (mapcat #(keys (get-in % [:code :avoid])) completed))]
                 {:case case-name
                  :version version-name
                  :condition condition-name
                  :mode (some :mode scores)
                  :runs (count rs)
                  :completed (count completed)
                  :behavior-passes (when has-behavior?
                                     (count (filter behavior-pass? completed)))
                  :timeouts (count (filter #(= "timeout" (:outcome %)) scores))
                  :errors (count (filter #(= "error" (:outcome %)) scores))
                  :skill-loaded (when has-condition?
                                  (count (filter :skill-loaded scores)))
                  :answer-passes (when has-answer?
                                   (count (filter answer-pass? completed)))
                  :files-ok (when has-files?
                              (count (filter files-ok? completed)))
                  :code {:use (into {} (for [re use-rules]
                                         [re {:used (count (filter #(= "used" (get-in % [:code :use re :status])) completed))
                                              :illegal (count (filter #(= "illegal" (get-in % [:code :use re :status])) completed))
                                              :unused (count (filter #(= "unused" (get-in % [:code :use re :status])) completed))
                                              :met (count (filter #(true? (get-in % [:code :use re :met])) completed))}]))
                         :avoid (into {} (for [re avoid-rules]
                                           [re {:violated (count (filter #(get-in % [:code :avoid re :violated]) completed))}]))}})))))

;; --- rendering ----------------------------------------------------------

(defn- fmt-cell [x] (if (nil? x) "—" (str x)))

(defn- excerpt [answer]
  (let [text (str/join " " (str/split-lines (str/trim (or answer ""))))]
    (if (<= (count text) 240)
      text
      (let [head (subs text 0 240)
            cut (str/last-index-of head " ")]
        (str (if cut (subs head 0 cut) head) "…")))))

(defn- blockquote [text]
  (->> (str/split-lines text)
       (map #(str "> " %))
       (str/join "\n")))

(defn- cell-row [cell]
  (let [runs (:runs cell)
        completed (:completed cell)]
    (str/join " | "
              [(:version cell)
               (:condition cell)
               (fmt-cell (:mode cell))
               runs
               completed
               (if (nil? (:behavior-passes cell)) "—" (str (:behavior-passes cell) "/" completed))
               (:timeouts cell)
               (:errors cell)
               (if (nil? (:skill-loaded cell)) "—" (str (:skill-loaded cell) "/" runs))
               (if (nil? (:answer-passes cell)) "—" (str (:answer-passes cell) "/" completed))
               (if (nil? (:files-ok cell)) "—" (str (:files-ok cell) "/" completed))])))

(defn- frac [num den] (if (zero? den) "n/a" (str num "/" den)))

(defn- case-code-rules? [case-def]
  (boolean (or (seq (get-in case-def [:code :use]))
               (seq (get-in case-def [:code :avoid])))))

(defn- skill-arm-of [case-def condition-name]
  (some #(and (= (:name %) condition-name) (case*/skill-arm? %)) (:conditions case-def)))

(defn- control-arm-of [case-def condition-name]
  (some #(and (= (:name %) condition-name) (case*/control-arm? %)) (:conditions case-def)))

(defn arm-stats
  "Per-skill aggregates for one arm: how many attempts read SKILL.md, how many
  completed runs passed behavior, stayed clean, and met the version's gate.
  The event log decides the read even when the run later times out, so the
  trigger rate counts every attempt; a timeout or an adapter error stays in
  :n and in the cells' errors column and cannot judge the result. A completed
  run counts toward clean or gate only when its case carries such a rule, so
  a review case cannot inflate the code denominator."
  [collected case-defs skill arm?]
  (let [picks (->> collected
                   (keep (fn [r]
                           (when-let [c (get case-defs (:case r))]
                             (when (and (= skill (:skill c)) (arm? c (:condition r)))
                               r)))))
        completed (filter #(= "completed" (get-in % [:score :outcome])) picks)
        code-picks (filter #(case-code-rules? (get case-defs (:case %))) completed)
        behavior-picks (filter #(some? (get-in % [:score :behavior])) completed)
        gate-picks (filter #(gate-exercised? (get case-defs (:case %)) (:version %) (:score %))
                           completed)]
    {:n (count picks)
     :loaded (count (filter #(get-in % [:score :skill-loaded]) picks))
     :behavior [(count (filter #(behavior-pass? (:score %)) behavior-picks))
                (count behavior-picks)]
     :clean [(count (filter #(clean-code? (:score %)) code-picks)) (count code-picks)]
     :gate [(count (filter #(gate-met? (:score %)) gate-picks)) (count gate-picks)]}))

(defn- order-index [coll x]
  (let [i (count (take-while #(not= % x) coll))] (if (< i (count coll)) i (count coll))))

(defn- cell-version
  "runs/<case>/default/ holds a case without :versions."
  [cell]
  (when-not (= "default" (:version cell)) (:version cell)))

(defn- representative
  "The run the details block shows: the skill arm's run 1, lowest version,
  falling back to the first run found."
  [collected case-def]
  (let [versions (case*/versions-of case-def)
        conds (map :name (:conditions case-def))
        pick (fn [pred]
               (->> collected
                    (filter #(and (= (:case %) (:name case-def)) (pred %)))
                    (sort-by (juxt #(order-index conds (:condition %))
                                   #(order-index versions (cell-version %))
                                   :run))
                    first))]
    (or (pick #(contains? (set (map :name (filter case*/skill-arm? (:conditions case-def)))) (:condition %)))
        (pick (constantly true)))))

(defn- rule-key
  "score.json is read back with keywordized keys, so a case.edn rule string
  joins the parsed cells under its keyword."
  [re]
  (keyword re))

(defn- per-rule-rows [case-def cells]
  (let [conds (map :name (:conditions case-def))
        by-cond (group-by :condition cells)
        cell-for (fn [cond rule use?]
                   (let [cs (get by-cond cond)
                         n (reduce + (map :completed cs))]
                     (when (pos? n)
                       (if use?
                         (let [used (reduce + (map #(get-in % [:code :use (rule-key rule) :used]) cs))
                               illegal (reduce + (map #(get-in % [:code :use (rule-key rule) :illegal]) cs))
                               met (reduce + (map #(get-in % [:code :use (rule-key rule) :met]) cs))]
                           (str "met " met "/" n ", used " used "/" n ", illegal " illegal "/" n))
                         (let [violated (reduce + (map #(get-in % [:code :avoid (rule-key rule) :violated]) cs))]
                           (str "clean " (- n violated) "/" n))))))]
    (concat
     (for [rule (keys (get-in case-def [:code :use]))]
       [(str "`" rule "` ≥ " (get-in case-def [:code :use rule :min-version]))
        (map #(fmt-cell (cell-for % rule true)) conds)])
     (for [rule (get-in case-def [:code :avoid])]
       [(str "`" rule "`") (map #(fmt-cell (cell-for % rule false)) conds)]))))

(defn render
  "The report.md text for one results directory. case-defs carries the
  loaded scenarios for claim text, condition order, and the rule list."
  [collected case-defs meta*]
  (let [cells (summarize collected)
        by-skill (group-by (fn [c] (get-in case-defs [(:case c) :skill])) cells)
        lines (atom [])
        add (fn [& ls] (swap! lines into ls))]
    (add "# Skill benchmark report" "")
    (when meta*
      (add (str "Agent: " (or (:agent meta*) "?")
                (when (:agent-version meta*) (str " " (:agent-version meta*)))
                " · model: " (or (:model meta*) "?")
                (when (:harness-commit meta*) (str " · harness: " (:harness-commit meta*)))
                (when (:dirty meta*) " · dirty tree"))
           ""
           "Mode per cell: gate = temperature 0, sampling = the case's temperature."
           ""))
    (doseq [skill (sort (remove nil? (keys by-skill)))]
      (let [skill-cells (get by-skill skill)
            skill-arm (arm-stats collected case-defs skill skill-arm-of)
            control (arm-stats collected case-defs skill control-arm-of)]
        (add (str "## " skill) "")
        (add (str "Trigger rate: " (frac (:loaded skill-arm) (:n skill-arm))
                  " skill-arm runs read SKILL.md. Effect (skill arm vs control): behavior "
                  (frac (first (:behavior skill-arm)) (second (:behavior skill-arm)))
                  " vs " (frac (first (:behavior control)) (second (:behavior control)))
                  " · clean code " (frac (first (:clean skill-arm)) (second (:clean skill-arm)))
                  " vs " (frac (first (:clean control)) (second (:clean control)))
                  " · gate met " (frac (first (:gate skill-arm)) (second (:gate skill-arm)))
                  " vs " (frac (first (:gate control)) (second (:gate control)))
                  ".")
             "")
        (doseq [case-name (distinct (map :case skill-cells))]
          (let [case-def* (get case-defs case-name)
                versions (case*/versions-of case-def*)
                conds (map :name (:conditions case-def*))
                case-cells (->> cells
                                (filter #(= case-name (:case %)))
                                (sort-by (juxt #(order-index versions (cell-version %))
                                               #(order-index conds (:condition %)))))]
            (add (str "### " case-name) "")
            (add (str "Claim: " (:claim case-def*)) "")
            (add "| version | condition | mode | runs | completed | behavior | timeouts | errors | skill loaded | answer | files |")
            (add "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")
            (doseq [cell case-cells]
              (add (str "| " (cell-row cell) " |")))
            (add "")
            (when (or (seq (get-in case-def* [:code :use])) (seq (get-in case-def* [:code :avoid])))
              (add "Per-rule counts by condition:")
              (add "")
              (add (str "| rule | " (str/join " | " (map :name (:conditions case-def*))) " |"))
              (add (str "| --- | " (str/join " | " (repeat (count (:conditions case-def*)) "---")) " |"))
              (doseq [[label vals] (per-rule-rows case-def* case-cells)]
                (add (str "| " label " | " (str/join " | " vals) " |")))
              (add ""))
            (let [rep (representative collected case-def*)]
              (when rep
                (add (str "<details><summary>Answer and diff — " (:case rep) ", "
                          (:condition rep) ", " (:version rep) ", run " (:run rep)
                          "</summary>") "")
                (add "**Answer**" "")
                (add (blockquote (excerpt (:answer rep))) "")
                (add "**Diff** (a = fixture, b = run)" "")
                (add "```diff")
                (if (str/blank? (:diff rep)) (add "(no changes)") (add (str/trim (:diff rep))))
                (add "```")
                (add "")
                (add "</details>")
                (add "")))))))
    (str/join "\n" (concat @lines [""]))))

(defn- case-defs-of
  "The loaded scenarios keyed by case name: claim text, condition order,
  rules."
  [root]
  (when (fs/exists? (u/scenarios-dir root))
    (->> (case*/load-all root) :cases (map (fn [c] [(:name c) c])) (into {}))))

(defn- dir-meta [dir]
  (let [f (fs/path dir "meta.json")]
    (when (fs/exists? f) (u/json-read f))))

(defn- label-of
  "The model a results directory measures; the directory name when meta.json
  is missing."
  [dir meta*]
  (or (:model meta*) (str (fs/file-name (fs/normalize (str dir))))))

(defn- agent-label
  "Agent name with its version: numbers do not cross agent versions either."
  [meta*]
  (str (or (:agent meta*) "?")
       (when (:agent-version meta*) (str " " (:agent-version meta*)))))

(defn write!
  "Regenerate summary.json and report.md under the results directory;
  returns the report text."
  [root results-dir]
  (let [collected (collect results-dir)
        cases (case-defs-of root)
        meta* (dir-meta results-dir)]
    (when (empty? collected)
      (binding [*out* *err*]
        (println "bench:report: no runs under" (str results-dir) "; run mise run bench:run first"))
      (System/exit 1))
    (u/json-write (fs/path results-dir "summary.json") {:cells (summarize collected)})
    (let [text (render collected cases meta*)]
      (spit (str (fs/path results-dir "report.md")) text)
      text)))

(defn combined
  "The table several results directories need: `bench:run --out` keeps one
  directory per model, and the numbers only compare when they sit side by
  side. One row per directory, skill, and arm."
  [root dirs]
  (let [cases (case-defs-of root)
        head ["# Skill benchmark combined report" ""
              (str "Directories: "
                   (str/join ", " (map #(str (fs/relativize root %)) dirs)))
              ""]
        rows (for [dir dirs
                   :let [collected (collect dir)
                         meta* (dir-meta dir)
                         label (label-of dir meta*)
                         agent (agent-label meta*)
                         skills (sort (distinct (keep #(get-in cases [(:case %) :skill]) collected)))]
                   skill skills
                   [arm-name arm?] [["skill" skill-arm-of] ["control" control-arm-of]]
                   :let [s (arm-stats collected cases skill arm?)]
                   :when (pos? (:n s))]
               (str "| " label " | " agent " | " skill " | " arm-name " | " (:n s)
                    " | " (if (= "skill" arm-name) (frac (:loaded s) (:n s)) "—")
                    " | " (frac (first (:behavior s)) (second (:behavior s)))
                    " | " (frac (first (:clean s)) (second (:clean s)))
                    " | " (frac (first (:gate s)) (second (:gate s))) " |"))]
    (str/join "\n" (concat head
                           ["| model | agent | skill | arm | runs | trigger rate | behavior | clean code | gate met |"
                            "| --- | --- | --- | --- | --- | --- | --- | --- | --- |"]
                           rows [""]))))

(defn- default-dirs
  "bench/results itself, or its per-model subdirectories when a run used
  --out: `mise run bench:report` then shows every model."
  [root]
  (let [d (u/results-dir root)]
    (cond
      (fs/exists? (fs/path d "runs")) [d]
      (fs/exists? d) (->> (fs/list-dir d)
                          (filter fs/directory?)
                          (filter #(fs/exists? (fs/path % "runs")))
                          (sort-by str)
                          vec)
      :else [])))

(defn -main
  "Regenerate the report for bench/results, or combine the given results
  directories into one table (written next to them as combined.md when they
  share a parent)."
  [& args]
  (let [root (u/repo-root)
        given (->> args (remove str/blank?) (mapv #(fs/path root %)))
        dirs (if (seq given) given (default-dirs root))]
    (when (empty? dirs)
      (binding [*out* *err*]
        (println "bench:report: no runs under" (str (u/results-dir root))
                 "; run mise run bench:run first"))
      (System/exit 1))
    (doseq [d dirs
            :when (not (fs/exists? (fs/path d "runs")))]
      (binding [*out* *err*]
        (println "bench:report: no runs under" (str d)))
      (System/exit 1))
    (if (= 1 (count dirs))
      (do (println (write! root (first dirs)))
          (System/exit 0))
      (let [text (combined root dirs)
            shared (when (apply = (map #(str (fs/parent %)) dirs))
                     (fs/parent (first dirs)))]
        (println text)
        (when shared
          (let [f (fs/path shared "combined.md")]
            (spit (str f) text)
            (println "bench:report: wrote" (str f))))
        (System/exit 0)))))
