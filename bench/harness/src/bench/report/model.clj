(ns bench.report.model
  "Per-run evaluation for the report: which arm a condition is, which checks a
  score carries, whether the run passed the claim, the aggregates behind the
  tables, the representative run of each arm, and the verdict derived from
  the counts. Pure functions shared by the HTML and Markdown renderers."
  (:require [clojure.string :as str]))

;; --- arms ---------------------------------------------------------------

(defn arm-kind
  "The arm a condition names. The case owns the condition, so nothing here
  depends on the literal names `noskill`, `skill`, or `forced`."
  [condition]
  (cond
    (nil? condition) :unknown
    (empty? (:skills condition)) :control
    (:prompt-prefix condition) :forced
    :else :auto))

(defn arm-label [arm]
  (case arm
    :control "No skill"
    :auto "With skill"
    :forced "With prompt"
    "Unknown"))

;; --- reruns -------------------------------------------------------------

(defn rerun-cells
  "The cells a model's meta.json records as later reruns, once per cell even
  when the same cell was rerun more than once."
  [model]
  (vec (distinct (mapcat :cells (get-in model [:meta :reruns])))))

(defn rerun-cases
  "The case names with at least one later rerun in these models."
  [models]
  (set (map :case (mapcat rerun-cells models))))

;; --- gates and checks ---------------------------------------------------

(defn gate-rule-met?
  "Did one `:use` rule meet the version's expectation? The scorer records
  `:met` from the rule's `:min-version` and the run's `:status`; the report
  reads that value rather than re-deriving the version ordering."
  [_version rule]
  (true? (:met rule)))

(defn- behavior-check [score]
  (when (some? (:behavior score))
    (let [behavior (:behavior score)]
      {:name :behavior
       :label "B"
       :ok (boolean (and (seq behavior) (every? :pass behavior)))
       :detail (str/join " / " (map :command behavior))})))

(defn- gate-check [version score]
  (let [use (get-in score [:code :use])]
    (when (seq use)
      {:name :gate
       :label "G"
       :ok (every? #(gate-rule-met? version %) (vals use))
       :detail (str/join ", "
                         (for [[re rule] use]
                           (str re " ≥ " (or (:min-version rule) "?"))))})))

(defn- answer-check [score]
  (when (some? (:answer score))
    {:name :answer
     :label "A"
     :ok (boolean (get-in score [:answer :pass]))
     :detail "answer regex"}))

(defn- style-check [score]
  (let [avoid (get-in score [:code :avoid])]
    (when (seq avoid)
      {:name :style
       :label "S"
       :ok (every? #(not (:violated %)) (vals avoid))
       :detail (str (count avoid) " anti-pattern rules")})))

(defn- files-check [score]
  (let [files (:files score)]
    (when (seq files)
      {:name :files
       :label "F"
       :ok (every? :identical (vals files))
       :detail (str/join ", " (keys files))})))

(defn checks
  "The checks this run actually carries, in report order: behavior, gate,
  answer, style, files. A check the case does not define is absent, not a
  pass."
  ([score] (checks nil score))
  ([version score]
   (vec (keep #(% version score)
              [(fn [_ s] (behavior-check s))
               gate-check
               (fn [_ s] (answer-check s))
               (fn [_ s] (style-check s))
               (fn [_ s] (files-check s))]))))

(defn failed-checks [checks]
  (mapv :name (filter #(false? (:ok %)) checks)))

(defn assess-claim
  "nil when the run carries no check to judge; false for a timeout, an error,
  or any failed check; true only when the run completed and every present
  check passed. A timeout is a failed attempt, not a wrong answer."
  [score version]
  (let [cs (checks version score)]
    (cond
      (empty? cs) nil
      (not= "completed" (:outcome score)) false
      :else (every? :ok cs))))

(defn claim-pass? [score version]
  (true? (assess-claim score version)))

(defn evaluate
  "Annotate one collected run with its checks and claim. `:claim` stays nil
  when nothing can be assessed, so a no-check run does not read as a pass."
  [run]
  (let [score (:score run)
        cs (checks (:version run) score)
        claim (assess-claim score (:version run))]
    (assoc run
           :loaded (boolean (:skill-loaded score))
           :completed? (= "completed" (:outcome score))
           :checks cs
           :failed (failed-checks cs)
           :claim claim)))

;; --- aggregates ---------------------------------------------------------

(defn- count-claims [runs]
  (count (filter #(true? (:claim %)) runs)))

(defn stats
  "Attempts, completed runs, claim passes, timeouts, errors, and the loaded
  and unloaded splits. Pass denominators are attempts: a timeout stays in
  the denominator and can never add a pass."
  [runs]
  (let [runs (vec runs)
        loaded (filter :loaded runs)
        unloaded (remove :loaded runs)]
    {:n (count runs)
     :completed (count (filter :completed? runs))
     :assessed (count (filter #(seq (:checks %)) runs))
     :claims (count-claims runs)
     :loaded (count loaded)
     :loaded-claims (count-claims loaded)
     :unloaded (count unloaded)
     :unloaded-claims (count-claims unloaded)
     :timeouts (count (filter #(= "timeout" (get-in % [:score :outcome])) runs))
     :errors (count (filter #(= "error" (get-in % [:score :outcome])) runs))}))

(defn by-arm [runs arm]
  (filter #(= arm (:arm %)) runs))

(defn pct [a b]
  (when (pos? b)
    (* 100.0 (/ (double a) (double b)))))

(defn fmt-pct [a b]
  (if-let [p (pct a b)]
    (-> (String/format java.util.Locale/ENGLISH "%.1f" (object-array [p]))
        (str/replace #"\.0$" "")
        (str "%"))
    "—"))

(defn points
  "The difference between two pass rates in percentage points, formatted to
  one decimal. Nil when either side has no runs."
  [a b c d]
  (when (and (pos? b) (pos? d))
    (let [delta (- (pct a b) (pct c d))]
      (-> (String/format java.util.Locale/ENGLISH "%.1f" (object-array [delta]))
          (str/replace #"\.0$" "")))))

(defn ratio-runs
  "A pass count with its denominator and unit: `27/30 runs`. The unit is the
  denominator, so a reader never mistakes a run count for a task count."
  [a b]
  (if (zero? b)
    "—"
    (str a "/" b " " (if (= 1 b) "run" "runs"))))

(defn effect
  "The measured comparison behind a verdict: the with-skill arm that loaded
  the skill against the no-skill arm, with the with-prompt ceiling. Counts,
  never a single percentage."
  [runs]
  (let [auto (stats (by-arm runs :auto))
        control (stats (by-arm runs :control))
        forced (stats (by-arm runs :forced))]
    {:auto (:n auto)
     :auto-claims (:claims auto)
     :loaded (:loaded auto)
     :loaded-claims (:loaded-claims auto)
     :control (:n control)
     :control-claims (:claims control)
     :forced (:n forced)
     :forced-claims (:claims forced)
     :delta (points (:loaded-claims auto) (:loaded auto)
                    (:claims control) (:n control))}))

(def verdict-min-runs
  "Below this many attempts per compared arm a verdict is provisional: one run
  can flip a cell."
  3)

(defn- timeout-only-misses?
  "True when every loaded run without a claim ended in a timeout. Those runs
  censored the answer instead of showing a wrong or incomplete one; a
  completed check miss still means the body lacks the decision."
  [runs]
  (let [misses (filter #(and (:loaded %) (not (true? (:claim %)))) runs)]
    (and (seq misses)
         (every? #(= "timeout" (get-in % [:score :outcome])) misses))))

(defn verdict
  "One decision tag from the counts, in the order a reader should fix them:
  no automatic arm, the skill never loaded, loaded runs still missed a check,
  the control already matched the skill, otherwise the skill worked. A loaded
  run that only timed out is `timeout-limited`, not a body gap: the budget
  censored the answer. A comparison needs control runs; without them the
  verdict stops at :no-control rather than claiming an effect. A verdict from
  fewer than `verdict-min-runs` attempts per compared arm is provisional."
  [runs]
  (let [{:keys [auto loaded loaded-claims control control-claims]} (effect runs)
        v (cond
            (zero? auto)
            {:kind :untested
             :label "untested"
             :detail "No with-skill runs: nothing measures discovery."}

            (zero? loaded)
            {:kind :never-loaded
             :label "never loads"
             :detail "No with-skill run opened the skill: a description problem, not a body problem."}

            (< loaded-claims loaded)
            (if (timeout-only-misses? runs)
              {:kind :timeout-limited
               :label "timeout-limited"
               :detail "Every loaded run that did not pass ended in a timeout: the budget censored the answer, not a check."}
              {:kind :body-gap
               :label "body gap"
               :detail "Loaded runs still missed a check: the body or a reference does not carry the decision."})

            (zero? control)
            {:kind :no-control
             :label "no baseline"
             :detail "No runs without the skill: the skill's effect cannot be compared."}

            (>= (* control-claims loaded) (* loaded-claims control))
            {:kind :no-effect
             :label "no measured effect"
             :detail "The no-skill arm passed at least as often as the loaded arm."}

            :else
            {:kind :works
             :label "works when loaded"
             :detail "Loaded runs passed more often than the no-skill arm."})]
    (assoc v :provisional? (or (< auto verdict-min-runs)
                               (< control verdict-min-runs)))))

(defn verdict-tag [v]
  (case (:kind v)
    :works {:kind "ok" :label (:label v)}
    :body-gap {:kind "bad" :label (:label v)}
    :timeout-limited {:kind "warn" :label (:label v)}
    {:kind "warn" :label (:label v)}))

(defn loaded-split?
  "True when some completed with-skill run did not read the skill. Only then
  does a loaded-only column carry information the with-skill total does not."
  [runs]
  (boolean (some #(and (= :auto (:arm %))
                       (:completed? %)
                       (not (:loaded %)))
                 runs)))

(def check-order
  "Report order of the checks; a check a case does not define is absent."
  [:behavior :gate :answer :style :files])

(def check-label
  {:behavior "Behavior" :gate "Gate" :answer "Answer" :style "Style" :files "Files"})

(defn check-stats
  "Per-check counts over completed runs, split by arm and by whether the
  automatic run loaded the skill: {check {:control {:n 1 :pass 1} ...}}.
  A check the run does not carry is not a fail and adds no denominator."
  [runs]
  (reduce
   (fn [acc run]
     (if-not (:completed? run)
       acc
       (reduce
        (fn [acc check]
          (let [arms (cond-> [(:arm run)]
                       (and (= :auto (:arm run)) (:loaded run)) (conj :loaded))]
            (reduce (fn [acc arm]
                      (-> acc
                          (update-in [(:name check) arm :n] (fnil inc 0))
                          (update-in [(:name check) arm :pass]
                                     (fnil + 0) (if (:ok check) 1 0))))
                    acc arms)))
        acc (:checks run))))
   {} runs))

(defn- use-status
  "The scorer writes JSON, which reads back with keyword keys; the case's rule
  is a string. Match by name so a rule with a leading colon or a backslash
  still lines up."
  [run rule]
  (let [use (get-in run [:score :code :use])
        k (some (fn [k]
                  (when (= rule (if (keyword? k) (name k) (str k))) k))
                (keys use))]
    (get-in use [k :status])))

(defn gate-stats
  "Per `:use` rule and version, the status counts by arm over completed runs.
  `:illegal` on a below-minimum version is the gate violation the versions
  skill exists to prevent; `:unused` on a version that has the form is a miss."
  [runs case-def versions]
  (let [rules (vec (keys (get-in case-def [:code :use])))
        completed (filter :completed? runs)]
    (for [rule rules
          version (vec (or (seq versions) ["default"]))
          :let [vr (filter #(= version (or (:version %) "default")) completed)]
          :when (seq vr)
          :let [by-arm (fn [arm]
                         (let [statuses (keep #(use-status % rule)
                                              (filter #(= arm (:arm %)) vr))]
                           (into {}
                                 (for [status ["used" "illegal" "unused"]]
                                   [(keyword status)
                                    (count (filter #{status} statuses))]))))]]
      {:rule rule
       :version version
       :control (by-arm :control)
       :auto (by-arm :auto)
       :forced (by-arm :forced)})))

(defn diff-stats
  "Files touched and lines added/removed in a unified diff; nil for a blank
  patch. A `+++`/`---` header is not a changed line."
  [diff]
  (when-not (str/blank? (str diff))
    (let [lines (str/split-lines (str diff))]
      {:files (->> lines
                   (keep #(second (re-matches #"^\+\+\+ (?:b/)?(.+)$" %)))
                   distinct
                   vec)
       :added (count (filter #(and (str/starts-with? % "+")
                                   (not (str/starts-with? % "+++")))
                             lines))
       :removed (count (filter #(and (str/starts-with? % "-")
                                     (not (str/starts-with? % "---")))
                               lines))})))

(defn skill-tags
  "The badges a skill page shows: the verdict, whether the sample is
  provisional, and how often the automatic arm found the skill. A `never
  loads` verdict already states the zero, so the trigger badge appears only
  when some runs did load it."
  [runs]
  (let [v (verdict runs)
        {:keys [auto loaded]} (effect runs)]
    (cond-> [(verdict-tag v)]
      (:provisional? v)
      (conj {:kind "warn" :label "provisional"})

      (and (pos? auto) (pos? loaded) (< loaded auto))
      (conj {:kind "warn" :label (str "loaded " (ratio-runs loaded auto))}))))

;; --- text ---------------------------------------------------------------

(defn- without-fenced-code [text]
  (-> text
      (str/replace #"(?s)```.*?```" " ")
      (str/replace #"(?s)~~~.*?~~~" " ")))

(defn- without-heading-markers [text]
  (-> text
      (str/replace #"(?m)^\s{0,3}#{1,6}\s+" "")
      (str/replace #"(?m)\s+#{1,6}\s*$" "")))

(defn- without-fence-lines [text]
  (str/replace text #"(?m)^\s*(?:```|~~~).*$" " "))

(defn- clip [text limit]
  (if (<= (count text) limit)
    text
    (let [head (subs text 0 limit)
          cut (str/last-index-of head " ")]
      (str (if cut (subs head 0 cut) head) "…"))))

(defn plain-excerpt
  "The ledger's answer column: no Markdown syntax survives, only words."
  ([text] (plain-excerpt text 260))
  ([text limit]
   (let [raw (or text "")
         prose (str/trim (without-fenced-code raw))
         flat (-> (if (str/blank? prose) (without-fence-lines raw) prose)
                  (str/replace #"`([^`]*)`" "$1")
                  without-heading-markers
                  (str/replace #"(?m)^\s*[-*+]\s+" "")
                  (str/replace #"\[([^\]]+)\]\([^)]+\)" "$1")
                  (str/replace #"[*_>#]" " ")
                  (str/replace #"\s+" " ")
                  str/trim)]
     (clip flat limit))))
