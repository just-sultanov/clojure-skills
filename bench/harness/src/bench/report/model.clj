(ns bench.report.model
  "Per-run evaluation for the report: which arm a condition is, which checks a
  score carries, whether the run passed the claim, the aggregates behind the
  tables, the representative run of each arm, and the sentences the report
  derives from the counts. Pure functions shared by the HTML and Markdown
  renderers."
  (:require [bench.version :as version]
            [clojure.string :as str]))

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
    :control "Control"
    :auto "Auto"
    :forced "Forced"
    "Unknown"))

;; --- gates and checks ---------------------------------------------------

(defn gate-rule-met?
  "Did one `:use` rule meet the version's expectation? Trust `:met` when the
  scorer recorded it. Older results predate the key; recompute from `:status`
  and `:min-version`: above the minimum a `used` form passes, below it an
  `unused` form passes, and `illegal` always fails. `bench.version/at-least?`
  owns the ordering, including the two-part minimum that admits the minor's
  pre-releases."
  [version rule]
  (if (contains? rule :met)
    (true? (:met rule))
    (let [{:keys [status min-version]} rule]
      (cond
        (= status "illegal") false
        (nil? min-version) (= status "used")
        :else (let [at (version/at-least? version min-version)]
                (if (nil? at)
                  false
                  (if at (= status "used") (= status "unused"))))))))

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
  "At most one run per card: control, auto unloaded, auto loaded, forced.
  Prefer the first version where the automatic arm has both a loaded and an
  unloaded run; if no version has both, use the first version with an auto
  run. Within that version take the first completed run (lowest number), or
  the first run when none completed. The forced card uses the highest version
  with a forced run, because the newest form is the one the skill must gate;
  a missing control run in the preferred version falls back to its first run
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

(defn skill-tags
  "The two gaps a skill page can name: the description did not fire, or the
  body did not carry a run that did fire."
  [runs]
  (let [auto (by-arm runs :auto)
        auto-stats (stats auto)
        trigger-gap? (< (:loaded auto-stats) (:n auto-stats))
        body-gap? (some #(and (:loaded %) (seq (:failed %))) runs)]
    (cond-> []
      trigger-gap? (conj {:kind "warn" :label "trigger gap"})
      body-gap? (conj {:kind "bad" :label "body gap"})
      (and (not trigger-gap?) (not body-gap?))
      (conj {:kind "ok" :label "no gap measured"}))))

(defn diagnosis
  "Factual sentences for one model and task. Every sentence is a count the
  page also shows; no claim about discovery unless the counts support it."
  [model-label runs case-name versions]
  (let [auto (stats (by-arm runs :auto))
        control (stats (by-arm runs :control))
        forced (stats (by-arm runs :forced))
        parts
        (cond-> []
          (zero? (:n auto))
          (conj (str "No automatic runs for " model-label "."))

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
          (conj (str "Control " (:claims control) "/" (:n control)
                     (when (pos? (:n forced))
                       (str ", forced " (:claims forced) "/" (:n forced)))
                     "."))

          (and (zero? (:loaded auto))
               (> (:claims forced) (:claims auto)))
          (conj "Forcing the skill is what moved this task.")

          (and (pos? (:n forced)) (< (* 2 (:claims forced)) (:n forced))
               (pos? (:n control)) (< (* 2 (:claims control)) (:n control)))
          (conj "Even forced, the pass rate is low: the body or the model is the limit here.")

          (and (= case-name "gate-config")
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
                  (str "On " top ", forced runs passed " (:claims top-forced) "/"
                       (:n top-forced) ": the answer may name the version without "
                       "writing the form."))))]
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
