(ns bench.scoring
  "Score one run against its case rules on four kinds of evidence: behavior
  commands that must exit 0, code regexes over the edited source (a :use rule
  names the minimum release of the form; a match on an older version is
  illegal), answer regexes over the final assistant message, and files that
  must stay byte-identical. Comments and string contents are not code: text
  that names a form does not use it. Whether the skill was loaded comes from
  the normalized event log, never from the raw transcript."
  (:require [babashka.fs :as fs]
            [bench.util :as u]
            [bench.version :as version]
            [cheshire.core :as json]
            [clojure.string :as str]))

(def ^:const behavior-timeout
  "Seconds each :behavior command may run; expiry is a timeout outcome,
  distinct from a fail."
  120)

(def ^:const behavior-output-limit
  "Evidence kept per :behavior command. A fixed prefix keeps score.json
  deterministic: some failures end with a report path under a random
  temp name."
  400)

(defn- generated-path?
  "Build output is not source: the Clojure CLI's cache and target/ hold
  generated copies, and the diff excludes .cpcache for the same reason. A
  :code regex must judge what the agent wrote, not what a tool produced."
  [rel]
  (boolean (re-find #"(^|/)(\.cpcache|target|\.git)(/|$)" (str rel))))

(defn- clojure-source?
  "Files whose ; starts a line comment and whose strings are prose. The
  :code rules judge Clojure forms, not text a comment or docstring names."
  [path]
  (contains? #{"clj" "cljc" "cljs" "edn"} (fs/extension path)))

(defn- executed-string?
  "True when the text before the opening quote ends with read-string or
  load-string: that literal is Clojure source, not prose."
  [text start]
  (boolean (re-find #"(?:^|[\s(])(?:clojure\.core/)?(?:read-string|load-string)\s*$"
                    (subs text 0 start))))

(defn code-text
  "Clojure source with ; comments removed and string contents blanked: a
  :code rule judges code, not prose. A string passed to read-string or
  load-string is code and keeps its contents; a docstring or a plain string
  does not. Newlines survive, so a blanked string does not join the lines
  around it."
  [text]
  (let [n (count text)
        skip-string (fn [start]
                      (loop [j (inc start) escaped? false]
                        (if (>= j n)
                          n
                          (let [c (.charAt text j)]
                            (cond
                              escaped? (recur (inc j) false)
                              (= c \\) (recur (inc j) true)
                              (= c \") (inc j)
                              :else (recur (inc j) false))))))]
    (loop [i 0 out (StringBuilder.)]
      (if (>= i n)
        (str out)
        (let [c (.charAt text i)]
          (cond
            (= c \\)
            (do (.append out c)
                (when (< (inc i) n)
                  (.append out (.charAt text (inc i))))
                (recur (min n (+ i 2)) out))

            (= c \")
            (let [j (skip-string i)]
              (if (executed-string? text i)
                (let [end (if (= j n) n (dec j))]
                  (.append out (subs text (inc i) (max (inc i) end)))
                  (recur j out))
                (do (dotimes [k (- j i)]
                      (let [ch (.charAt text (+ i k))]
                        (.append out (if (= ch \newline) ch \space))))
                    (recur j out))))

            (= c \;)
            (recur (or (str/index-of text "\n" i) n) out)

            :else
            (do (.append out c)
                (recur (inc i) out))))))))

(defn- behavior-result [cmd workdir]
  (let [r (u/run-cmd cmd {:dir workdir :timeout behavior-timeout})
        out (str/trim (str (:out r) (when (seq (:err r)) (str "\n" (:err r)))))
        clipped (if (> (count out) behavior-output-limit)
                  (str (subs out 0 behavior-output-limit) "…")
                  out)]
    {:command (str/join " " cmd)
     :exit (:exit r)
     :timeout (= 124 (:exit r))
     :pass (zero? (:exit r))
     :output clipped}))

(defn run-behavior
  "Every :behavior command with its own outcome; nil when the case has none."
  [case workdir]
  (when (:behavior case)
    (mapv #(behavior-result % workdir) (:behavior case))))

(defn- text-of
  "Concatenated text of the workdir: :code regexes run over everything the
  agent left behind, minus generated build output. Clojure comments and
  string contents are left out so a rule judges code, not prose."
  [dir]
  (let [d (str dir)]
    (->> (fs/glob d "**" {:hidden true})
         (filter fs/regular-file?)
         (remove #(generated-path? (fs/relativize d %)))
         (map (fn [f]
                (try
                  (let [text (slurp (str f))]
                    (if (clojure-source? (str f)) (code-text text) text))
                  (catch Exception _ ""))))
         (str/join "\n"))))

(defn- eval-use
  "used = the gated form appears on a version that has it; illegal = it
  appears on an older version, the gate violation the version skill exists
  to prevent; unused = it does not appear. :expected is what the version asks
  for, so a version at or above :min-version that leaves the form out is a
  miss (:met false), not silence."
  [version rules text]
  (into {} (for [[re {:keys [min-version]}] rules]
             (let [status (cond
                            (not (re-find (re-pattern re) text)) "unused"
                            (or (nil? version) (version/at-least? version min-version)) "used"
                            :else "illegal")
                   expected (when version
                              (if (version/at-least? version min-version) "used" "unused"))]
               [re {:status status
                    :expected expected
                    :met (when expected (= expected status))
                    :min-version min-version}]))))

(defn- eval-avoid [rules text]
  (into {} (for [re rules]
             [re {:violated (boolean (re-find (re-pattern re) text))}])))

(defn- eval-answer
  "nil when there is no answer to judge (no rule, or no answer text)."
  [case answer-text]
  (when-some [any (some-> case :answer :any)]
    (when (some? answer-text)
      {:pass (boolean (some #(re-find (re-pattern %) answer-text) any))})))

(defn- file-identical? [a b]
  (and (fs/exists? a) (fs/exists? b)
       (java.util.Arrays/equals ^bytes (fs/read-all-bytes (str a))
                                ^bytes (fs/read-all-bytes (str b)))))

(defn- eval-files [case workdir pristine]
  (into {} (for [f (:files case)]
             [f {:identical (boolean (file-identical? (fs/path (str workdir) f)
                                                      (fs/path (str pristine) f)))}])))

(defn- parse-events
  "One JSON object per line; malformed lines are skipped."
  [path]
  (try
    (->> (str/split-lines (slurp (str path)))
         (keep #(try (json/parse-string % true) (catch Exception _ nil))))
    (catch Exception _)))

(defn- skill-name-of
  "The directory name in .../<skill>/SKILL.md."
  [path]
  (let [parts (str/split (str path) #"/")]
    (when (and (> (count parts) 1) (= "SKILL.md" (last parts)))
      (last (butlast parts)))))

(defn skills-read
  "Skill names this condition shows that the agent opened, first-seen
  order."
  [events-path condition]
  (let [own (set (:skills condition))]
    (into [] (comp (filter #(= "skill-read" (:type %)))
                   (map #(skill-name-of (:path %)))
                   (filter own)
                   (distinct))
          (parse-events events-path))))

(defn score
  "Score one run in workdir against pristine (the untouched materialized
  fixture). ctx carries :version :condition :run :mode :outcome and the
  run-only evidence: :answer-text and :events (path to the normalized event
  log). A ctx without condition/answer/events scores a materialized
  solution."
  [case workdir pristine {:keys [version condition run mode outcome answer-text events]}]
  (let [text (text-of workdir)
        code (:code case)
        read (when (and (some? condition) (some? events))
               (skills-read events condition))]
    (cond-> {:case (:name case)
             :skill (:skill case)
             :version version
             :condition (:name condition)
             :run run
             :mode mode
             :outcome outcome
             :behavior (run-behavior case workdir)
             :code {:use (eval-use version (:use code) text)
                    :avoid (eval-avoid (:avoid code) text)}
             :answer (eval-answer case answer-text)
             :files (eval-files case workdir pristine)}
      (some? read) (assoc :skills-read read
                          :skill-loaded (boolean (seq read))))))
