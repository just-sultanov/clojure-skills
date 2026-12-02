(ns bench.report.model
  "Per-run evaluation for the report: which arm a condition is, which checks a
  score carries, whether the run passed the claim, the aggregates behind the
  tables, the representative run of each arm, and the sentences the report
  derives from the counts. Pure functions shared by the HTML and Markdown
  renderers."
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

(defn comparisons
  "Per model, case, and version, the loaded with-skill runs against the no-skill
  arm. Only cells that have both count; each is :win, :tie, or :loss for the skill.
  This is the paired read the pooled headline cannot give."
  [runs]
  (->> (group-by (juxt #(or (:model-slug %) (:model %) "?") :case :version) runs)
       (keep (fn [[[model case version] rs]]
               (let [loaded (filter #(and (= :auto (:arm %)) (:loaded %)) rs)
                     control (filter #(= :control (:arm %)) rs)
                     lp (count (filter #(true? (:claim %)) loaded))
                     cp (count (filter #(true? (:claim %)) control))
                     ln (count loaded)
                     cn (count control)]
                 (when (and (pos? ln) (pos? cn))
                   {:model model :case case :version version
                    :loaded ln :loaded-pass lp
                    :control cn :control-pass cp
                    :outcome (cond
                               (> (* lp cn) (* cp ln)) :win
                               (< (* lp cn) (* cp ln)) :loss
                               :else :tie)}))))
       vec))

(defn paired
  "How many matched cells the loaded arm won, tied, or lost."
  [runs]
  (let [cs (comparisons runs)]
    {:cells (count cs)
     :wins (count (filter #(= :win (:outcome %)) cs))
     :ties (count (filter #(= :tie (:outcome %)) cs))
     :losses (count (filter #(= :loss (:outcome %)) cs))}))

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

(defn frac [a b]
  (if (zero? b) "—" (str a "/" b)))

(defn order-index [coll x]
  (let [i (count (take-while #(not= % x) coll))]
    (if (< i (count coll)) i (count coll))))

(defn- version-of [run] (or (:version run) "default"))

(defn- version-order [versions runs]
  (let [declared (vec (or (seq versions) ["default"]))
        extra (->> runs (map version-of) distinct (remove (set declared)) sort)]
    (vec (concat declared extra))))

(defn representatives
  "At most one run per arm and read state: no skill, with skill unloaded,
  with skill loaded, with prompt. Prefer the first version where the automatic
  arm has both a loaded and an unloaded run; if no version has both, use the
  first version with an auto run. Within that version take the first completed
  run (lowest number), or the first run when none completed. The with-prompt
  representative uses the highest version with a forced run, because the newest
  form is the one the skill must gate; a missing no-skill run in the preferred
  version falls back to its first run
  in any version."
  [runs case-def]
  (let [runs (vec runs)
        order (version-order (:versions case-def) runs)
        autos (filter #(= :auto (:arm %)) runs)
        preferred (or (some (fn [v]
                              (let [at (filter #(= v (version-of %)) autos)]
                                (when (and (some :loaded at)
                                           (some (complement :loaded) at))
                                  v)))
                            order)
                      (some->> autos
                               (sort-by #(order-index order (version-of %)))
                               first
                               version-of))
        pick (fn [arm loaded]
               (let [candidates (filter #(and (= arm (:arm %))
                                              (or (nil? loaded) (= loaded (:loaded %))))
                                        runs)
                     same (when preferred
                            (filter #(= preferred (version-of %)) candidates))
                     pool (if (seq same) same candidates)]
                 (->> pool
                      (sort-by (juxt #(if (:completed? %) 0 1) :run))
                      first)))
        forced-version (some (fn [v]
                               (when (some #(and (= :forced (:arm %))
                                                 (= v (version-of %)))
                                           runs)
                                 v))
                             (reverse order))
        forced-pool (filter #(and (= :forced (:arm %))
                                  (or (nil? forced-version)
                                      (= forced-version (version-of %))))
                            runs)]
    {:control (pick :control nil)
     :auto-unloaded (pick :auto false)
     :auto-loaded (pick :auto true)
     :forced (->> forced-pool
                  (sort-by (juxt #(if (:completed? %) 0 1) :run))
                  first)}))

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

(defn verdict
  "One decision tag from the counts, in the order a reader should fix them:
  no automatic arm, the skill never loaded, loaded runs still missed a check,
  the control already matched the skill, otherwise the skill worked. A
  comparison needs control runs; without them the verdict stops at
  :no-control rather than claiming an effect. A verdict from fewer than
  `verdict-min-runs` attempts per compared arm is provisional."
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
            {:kind :body-gap
             :label "body gap"
             :detail "Loaded runs still missed a check: the body or a reference does not carry the decision."}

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
    {:kind "warn" :label (:label v)}))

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
      (conj {:kind "warn" :label (str "loads " loaded "/" auto)}))))

(defn diagnosis
  "Factual sentences for one model and task. Every sentence is a count the
  page also shows; no claim about discovery unless the counts support it.
  The gate sentence reads the case's `:use` rules, so a second gated case
  gets the same diagnosis without naming it here."
  [model-label runs case-def versions]
  (let [auto (stats (by-arm runs :auto))
        control (stats (by-arm runs :control))
        forced (stats (by-arm runs :forced))
        parts
        (cond-> []
          (zero? (:n auto))
          (conj (str "No runs with the skill available for " model-label "."))

          (pos? (:n auto))
          (conj (cond
                  (zero? (:loaded auto)) (str model-label " never opened the skill (0/"
                                              (:n auto) ").")
                  (= (:loaded auto) (:n auto)) (str model-label " opened it in every run ("
                                                    (:loaded auto) "/" (:n auto) ").")
                  :else (str model-label " opened it in " (:loaded auto)
                             "/" (:n auto) " runs.")))

          (pos? (:loaded auto))
          (conj (str "Loaded runs passed " (:loaded-claims auto) "/" (:loaded auto)
                     (when (pos? (:unloaded auto))
                       (str "; unloaded passed " (:unloaded-claims auto) "/"
                            (:unloaded auto)))
                     "."))

          (and (zero? (:loaded auto)) (pos? (:unloaded auto)))
          (conj (str "Unloaded runs passed " (:unloaded-claims auto) "/"
                     (:unloaded auto) "."))

          (and (pos? (:loaded auto))
               (= (:loaded-claims auto) (:loaded auto))
               (pos? (:unloaded auto))
               (zero? (:unloaded-claims auto)))
          (conj "No unloaded run passed.")

          (and (pos? (:loaded auto))
               (pos? (:unloaded-claims auto)))
          (conj (str (:unloaded-claims auto) " unloaded run"
                     (when (> (:unloaded-claims auto) 1) "s") " also passed."))

          (and (pos? (:loaded auto))
               (< (:loaded-claims auto) (:loaded auto)))
          (conj "Some loaded runs still missed a check.")

          (pos? (:n control))
          (conj (str "No skill " (:claims control) "/" (:n control)
                     (when (pos? (:n forced))
                       (str ", with prompt " (:claims forced) "/" (:n forced)))
                     "."))

          (and (pos? (:loaded auto))
               (pos? (:n control))
               (>= (* (:claims control) (:loaded auto))
                   (* (:loaded-claims auto) (:n control))))
          (conj "The no-skill arm passed at least as often as the loaded arm.")

          (and (zero? (:loaded auto))
               (> (:claims forced) (:claims auto)))
          (conj "Injecting the skill into the prompt is what moved this task.")

          (and (pos? (:n forced)) (< (* 2 (:claims forced)) (:n forced))
               (pos? (:n control)) (< (* 2 (:claims control)) (:n control)))
          (conj "Even with the skill in the prompt, the pass rate is low: the body or the model is the limit here.")

          (and (seq (get-in case-def [:code :use]))
               (seq versions)
               (let [top (last versions)
                     top-forced (stats (filter #(and (= top (version-of %))
                                                     (= :forced (:arm %)))
                                               runs))]
                 (and (pos? (:n top-forced))
                      (< (:claims top-forced) (:n top-forced)))))
          (conj (let [top (last versions)
                      top-forced (stats (filter #(and (= top (version-of %))
                                                      (= :forced (:arm %)))
                                                runs))]
                  (str "On " top ", with-prompt runs passed " (:claims top-forced) "/"
                       (:n top-forced) ": the body did not carry the gated form "
                       "even when injected."))))]
    (str/join " " (distinct parts))))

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

(defn excerpt
  "An answer as a short one-line quote: drop fenced source, heading markers,
  and inline code ticks, then clip at a word boundary."
  ([text] (excerpt text 240))
  ([text limit]
   (let [raw (or text "")
         prose (str/trim (without-fenced-code raw))
         flat (-> (if (str/blank? prose) (without-fence-lines raw) prose)
                  without-heading-markers
                  (str/replace #"`([^`]*)`" "$1")
                  (str/replace #"\s+" " ")
                  str/trim)]
     (clip flat limit))))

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
