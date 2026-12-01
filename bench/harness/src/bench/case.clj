(ns bench.case
  "case.edn loading, validation, and fixture materialization.

  A case is one claim: the prompt, the fixture, the versions, the conditions,
  and the rules that score it. The fixture ships as fixture/ plus overlay
  directories solution/ and solution-<version>/ that never reach a run."
  (:require [babashka.fs :as fs]
            [bench.util :as u]
            [bench.version :as version]
            [clojure.edn :as edn]
            [clojure.string :as str]))

(def ^:private solution-dir-name?
  "fixture/solution and fixture/solution-<version> never reach a run."
  (fn [name] (or (= name "solution") (str/starts-with? name "solution-"))))

(def ^:private defaults
  {:runs 1 :temperature 0 :timeout 200 :code {} :files []})

(defn versions-of [case] (or (:versions case) [nil]))

(defn mode-of
  "\"gate\" at temperature 0, \"sampling\" above it; the report labels the
  mode next to every cell."
  [case]
  (if (zero? (double (:temperature case))) "gate" "sampling"))

(defn prompt-for
  "The prompt already including the condition prefix."
  [case condition]
  (str (or (:prompt-prefix condition) "") (:prompt case)))

(defn condition-by-name [case name]
  (some #(when (= name (:name %)) %) (:conditions case)))

(defn forced? [condition] (boolean (:prompt-prefix condition)))

(defn skill-arm?
  "The arm the trigger rate counts: skills visible, not injected."
  [condition]
  (and (seq (:skills condition)) (not (forced? condition))))

(defn control-arm? [condition] (empty? (:skills condition)))

;; --- validation ---------------------------------------------------------

(defn- regex-ok?
  "Does the rule compile? A typo must fail bench:check, not a paid run."
  [s]
  (try
    (boolean (re-pattern s))
    (catch Exception _ false)))

(defn- validate-regexes [label xs errors]
  (doseq [x xs]
    (when-not (regex-ok? x)
      (swap! errors conj (str label ": regex does not compile: " (pr-str x))))))

(defn- validate-case [c label root errors]
  (let [skill (:skill c)
        fixture-dir (fs/path (:dir c) "fixture")]
    (when (or (not (string? skill)) (empty? skill))
      (swap! errors conj (str label ": :skill must be a name")))
    (when (and (string? skill) (not (fs/exists? (u/skill-dir root skill))))
      (swap! errors conj (str label ": :skill " (pr-str skill) " is not a directory under .apm/skills/")))
    ;; The directory files the case under one skill and --skill selects by it;
    ;; a case.edn that disagrees would be selected as one skill and reported
    ;; under another.
    (when (and (string? skill) (not= skill (str (fs/file-name (fs/parent (:dir c))))))
      (swap! errors conj (str label ": :skill " (pr-str skill) " must match its directory "
                              (pr-str (str (fs/file-name (fs/parent (:dir c))))))))
    (doseq [k [:claim :prompt]]
      (when (or (not (string? (get c k))) (str/blank? (str (get c k))))
        (swap! errors conj (str label ": :" (name k) " must be a non-empty string"))))
    (when (contains? c :reading)
      (when (or (not (string? (:reading c))) (str/blank? (:reading c)))
        (swap! errors conj (str label ": :reading must be a non-empty string when present"))))
    (when-not (and (vector? (:conditions c)) (seq (:conditions c)))
      (swap! errors conj (str label ": :conditions must be a non-empty vector")))
    (let [names (mapv :name (:conditions c))]
      (doseq [cond' (:conditions c)]
        (let [cnd (str label ": condition " (pr-str (:name cond')))]
          (when (or (not (string? (:name cond'))) (str/blank? (str (:name cond'))))
            (swap! errors conj (str label ": every condition needs a non-empty :name")))
          (when-not (and (vector? (:skills cond')) (every? string? (:skills cond')))
            (swap! errors conj (str cnd ": :skills must be a vector of skill names")))
          (doseq [s (:skills cond')]
            (when-not (fs/exists? (u/skill-dir root s))
              (swap! errors conj (str cnd ": :skills names " (pr-str s) ", not a directory under .apm/skills/"))))
          (when (and (:prompt-prefix cond')
                     (or (not (string? (:prompt-prefix cond'))) (empty? (:skills cond'))))
            (swap! errors conj (str cnd ": :prompt-prefix needs non-empty :skills")))))
      (when (not= (count names) (count (distinct names)))
        (swap! errors conj (str label ": condition names are not unique")))
      (when-not (some #(empty? (:skills %)) (:conditions c))
        (swap! errors conj (str label ": no control condition with empty :skills")))
      (when (some #(re-find #"[^a-z0-9-]" (str %)) names)
        (swap! errors conj (str label ": condition names use lowercase, digits and hyphens"))))
    (when-some [vs (:versions c)]
      (when-not (and (vector? vs) (seq vs) (every? string? vs))
        (swap! errors conj (str label ": :versions must be a non-empty vector of strings")))
      (doseq [v vs
              :when (string? v)]
        (when-not (version/parse v)
          (swap! errors conj (str label ": :versions entry " (pr-str v) " does not parse as a version")))
        (when (re-find #"[^A-Za-z0-9.+-]" v)
          (swap! errors conj (str label ": :versions entry " (pr-str v) " is not a safe directory name"))))
      (when (and (vector? vs) (not= (count vs) (count (distinct vs))))
        (swap! errors conj (str label ": :versions entries are not unique, two runs would share a directory"))))
    (doseq [k [:runs :timeout]]
      (when (and (contains? c k) (not (and (int? (get c k)) (pos? (get c k)))))
        (swap! errors conj (str label ": :" (name k) " must be a positive integer"))))
    (when (and (contains? c :temperature)
               (not (and (number? (:temperature c)) (>= (double (:temperature c)) 0))))
      (swap! errors conj (str label ": :temperature must be a number >= 0")))
    (when-some [b (:behavior c)]
      (when-not (and (vector? b) (seq b) (every? #(and (vector? %) (seq %) (every? string? %)) b))
        (swap! errors conj (str label ": :behavior must be a non-empty vector of command vectors"))))
    (let [code (:code c)]
      (when-not (map? code)
        (swap! errors conj (str label ": :code must be a map")))
      (doseq [[re rule] (:use code)]
        (when-not (regex-ok? re)
          (swap! errors conj (str label ": :use " (pr-str re) " does not compile")))
        (when-not (and (map? rule)
                       (string? (:min-version rule))
                       (version/parse (:min-version rule)))
          (swap! errors conj (str label ": :use " (pr-str re) " needs a :min-version that parses"))))
      (when (and (seq (:use code)) (not (seq (:versions c))))
        (swap! errors conj (str label ": :use rules need :versions to judge the gate")))
      (validate-regexes (str label ": :avoid") (:avoid code) errors))
    (when-some [a (:answer c)]
      (when-not (and (map? a) (vector? (:any a)) (seq (:any a)))
        (swap! errors conj (str label ": :answer must be {:any [regex...]}")))
      (validate-regexes (str label ": :answer") (:any a) errors))
    (doseq [f (:files c)]
      (when-not (and (string? f) (fs/exists? (fs/path fixture-dir f)))
        (swap! errors conj (str label ": :files entry " (pr-str f) " is missing from fixture/"))))
    (when-not (fs/exists? fixture-dir)
      (swap! errors conj (str label ": fixture/ is missing")))
    (when-not (fs/exists? (fs/path (:dir c) "readme.md"))
      (swap! errors conj (str label ": readme.md is missing")))))

;; --- loading -----------------------------------------------------------

(defn load-all
  "Every case under bench/scenarios. Returns {:cases [...] :errors [...]};
  each case carries :dir, :name, :skill, the merged edn, and :label."
  [root & {:keys [skills]}]
  (let [errors (atom [])
        raw (for [skill-dir (->> (fs/list-dir (u/scenarios-dir root))
                                 (filter fs/directory?)
                                 (sort-by fs/file-name))
                  :when (or (nil? skills) (contains? skills (str (fs/file-name skill-dir))))
                  case-dir (->> (fs/list-dir skill-dir)
                                (filter fs/directory?)
                                (sort-by fs/file-name))]
              {:dir (str case-dir)
               :skill (str (fs/file-name skill-dir))
               :name (str (fs/file-name case-dir))})
        cases (for [r raw
                    :let [label (str "bench/scenarios/" (:skill r) "/" (:name r))
                          edn-file (fs/path (:dir r) "case.edn")]]
                (if-not (fs/exists? edn-file)
                  (swap! errors conj (str label ": case.edn is missing"))
                  (try
                    (let [c (merge defaults r (edn/read-string (slurp (str edn-file))))]
                      (validate-case c label root errors)
                      (assoc c :label label))
                    (catch Exception e
                      (swap! errors conj (str label ": case.edn does not parse: "
                                              (.getMessage e)))
                      nil))))]
    (doseq [[n freq] (frequencies (remove nil? (map :name cases)))
            :when (> freq 1)]
      (swap! errors conj (str "bench/scenarios: case name " (pr-str n)
                              " is not unique across skills (results would collide)")))
    {:cases (vec (remove nil? cases)) :errors @errors}))

(defn die-on-errors!
  "Print every error and exit 1; otherwise return the cases."
  [{:keys [cases errors]}]
  (when (seq errors)
    (binding [*out* *err*]
      (doseq [e errors] (println "bench:" e)))
    (System/exit 1))
  cases)

;; --- materialization ----------------------------------------------------

(defn- bytes-contains? [^bytes hay ^bytes needle]
  (let [h (alength hay) n (alength needle)]
    (loop [i 0]
      (if (> (+ i n) h)
        false
        (if (loop [j 0]
              (cond (>= j n) true
                    (= (aget hay (+ i j)) (aget needle j)) (recur (inc j))
                    :else false))
          true
          (recur (inc i)))))))

(defn- substitute-version
  "Replace {{version}} in every file that carries the marker."
  [dir version]
  (let [marker (.getBytes "{{version}}" "UTF-8")]
    (doseq [f (fs/glob (str dir) "**")
            :when (fs/regular-file? f)
            :let [path (str f)]
            :when (bytes-contains? (fs/read-all-bytes path) marker)]
      (spit path (str/replace (slurp path) "{{version}}" version)))))

(defn- copy-fixture
  "fixture/ → dest, solution overlays excluded at every level."
  [from to]
  (fs/create-dirs to)
  (doseq [entry (fs/list-dir from)
          :when (not (solution-dir-name? (str (fs/file-name entry))))]
    (let [dest (fs/path to (fs/file-name entry))]
      (if (fs/directory? entry)
        (copy-fixture entry dest)
        ;; Attributes, not just bytes: a fixture script must keep its
        ;; executable bit to run from :behavior.
        (fs/copy entry dest {:copy-attributes true})))))

(defn materialize
  "Fresh fixture copy in dest, without solution overlays, {{version}}
  substituted. version nil = a case without :versions."
  [case version dest]
  (copy-fixture (fs/path (:dir case) "fixture") dest)
  (when version
    (substitute-version dest version))
  (str dest))

(defn materialize-solution
  "The fixture with solution/ and solution-<version>/ merged on top and
  {{version}} substituted: what a perfect run looks like."
  [case version dest]
  (materialize case version dest)
  (let [fixture (fs/path (:dir case) "fixture")
        overlays (cond-> [(fs/path fixture "solution")]
                   version (conj (fs/path fixture (str "solution-" version))))]
    (doseq [ov overlays
            :when (fs/exists? ov)]
      (fs/copy-tree ov dest {:replace-existing true})))
  (when version
    (substitute-version dest version))
  (str dest))

(defn has-solution? [case]
  (fs/exists? (fs/path (:dir case) "fixture" "solution")))

(defn contains-solution?
  "Does a materialized directory still hold a solution overlay? It never
  must: the answer key never reaches the agent."
  [dir]
  (some solution-dir-name?
        (map #(str (fs/file-name %))
             (concat (fs/list-dir dir)
                     (mapcat fs/list-dir (filter fs/directory? (fs/list-dir dir)))))))
