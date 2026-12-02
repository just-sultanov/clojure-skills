(ns bench.tester
  "Test the harness, not a skill: the unit suites for ordering, loading and
  scoring, then every canned run under bench/canned replayed through the
  real runner and scorer and compared with its expected score.json, and
  the aggregate report tree compared with the golden in _report/. No model,
  no key; the same ~/.m2 cache serves the behavior checks.

  --update regenerates expected/score.json and the _report tree (index.md
  exact, HTML as normalized structure files) after a deliberate change;
  review the diff before committing it."
  (:require [babashka.fs :as fs]
            [bench.adapter-test]
            [bench.case :as case*]
            [bench.case-test]
            [bench.checker-test]
            [bench.report :as report]
            [bench.report-markdown-test]
            [bench.report-test]
            [bench.runner :as runner]
            [bench.runner-test]
            [bench.scoring-test]
            [bench.util :as u]
            [bench.util-test]
            [bench.version-test]
            [clojure.edn :as edn]
            [clojure.string :as str]
            [clojure.test :as t]))

(defn- unit-tests
  "The pure pieces: version ordering, case loading, scoring, coverage
  parsing, the child environment."
  []
  (let [{:keys [fail error]}
        (t/run-tests 'bench.version-test 'bench.case-test
                     'bench.scoring-test 'bench.checker-test 'bench.util-test
                     'bench.runner-test 'bench.report-test 'bench.report-markdown-test
                     'bench.adapter-test)]
    (+ (or fail 0) (or error 0))))

(defn- entries
  "Every canned run directory: entry.edn names the cell it replays."
  [root]
  (let [td (u/canned-dir root)]
    (if-not (fs/exists? td)
      []
      (->> (fs/list-dir td)
           (filter fs/directory?)
           (filter #(fs/exists? (fs/path % "entry.edn")))
           (sort-by str)
           (mapv (fn [d]
                   {:dir (str d)
                    :spec (edn/read-string (slurp (str (fs/path d "entry.edn"))))}))))))

(defn- validate-entry!
  "The entry must name a real case, version and condition."
  [c spec]
  (let [label (str "bench/canned/" (pr-str (:case spec)))]
    (when (nil? c) (throw (ex-info (str label ": no such case") {})))
    (when (and (:version spec) (not (some #{(:version spec)} (case*/versions-of c))))
      (throw (ex-info (str label ": version " (pr-str (:version spec)) " is not in the case") {})))
    (when (nil? (case*/condition-by-name c (:condition spec)))
      (throw (ex-info (str label ": no condition " (pr-str (:condition spec))) {})))
    (when-not (pos-int? (or (:run spec) 0))
      (throw (ex-info (str label ": :run must be a positive integer") {})))))

(defn- compare-json
  "Semantic compare: true when the produced score equals the expected one.
  The caller prints both trees on a mismatch."
  [expected-file produced]
  (let [expected (u/json-read expected-file)]
    (= expected produced)))

(defn- report-files
  "The files a report root owns: index.md, index.html, skill pages, and task
  pages under skills/<skill>/."
  [dir]
  (let [dir (fs/path dir)
        index (fs/path dir "index.md")
        html (fs/path dir "index.html")
        skills (fs/path dir "skills")]
    (->> (concat (when (fs/exists? index) ["index.md"])
                 (when (fs/exists? html) ["index.html"])
                 (when (fs/exists? skills)
                   (for [f (concat (fs/glob (str skills) "*.html")
                                   (fs/glob (str skills) "**/*.html"))]
                     (str (fs/relativize dir f)))))
         distinct
         sort
         vec)))

(defn- golden-name
  "The golden file for a produced report file: Markdown stays exact, HTML is
  stored as its normalized structure so a CSS or class change is not a diff."
  [rel]
  (str/replace rel #"\.html$" ".structure"))

(defn- strip-block [text tag]
  (str/replace text
               (re-pattern (str "(?is)<" tag "\\b[^>]*>.*?</" tag ">"))
               ""))

(def ^:private kept-attrs
  "Attributes that carry the report's meaning; class and style are visual and
  must not force a golden update."
  #{"href" "id" "role" "type" "value" "for" "name" "content" "aria-label"})

(defn- keep-attr? [k]
  (or (contains? kept-attrs k)
      (str/starts-with? k "data-")
      (str/starts-with? k "aria-")))

(defn- tag-token [raw]
  (let [closing? (boolean (re-find #"(?i)^<\s*/" raw))
        name (some-> (re-find #"(?i)^<\s*/?\s*([a-z0-9:-]+)" raw) second str/lower-case)
        attrs (when-not closing?
                (->> (re-seq #"(?i)([a-z0-9:_-]+)\s*=\s*\"([^\"]*)\"" raw)
                     (keep (fn [[_ k v]]
                             (let [k (str/lower-case k)]
                               (when (keep-attr? k)
                                 (str k "=\"" v "\"")))))
                     sort
                     (str/join " ")))]
    (cond
      (nil? name) ""
      closing? (str "</" name ">")
      (str/blank? attrs) (str "<" name ">")
      :else (str "<" name " " attrs ">"))))

(defn- normalize-html
  "A deterministic semantic view of a page: comments, CSS, and JavaScript are
  dropped; tags and meaningful attributes stay; text keeps its order and
  whitespace is collapsed."
  [html]
  (let [cleaned (-> (str html)
                    (str/replace #"(?s)<!--.*?-->" "")
                    (strip-block "script")
                    (strip-block "style"))
        tokenized (str/replace cleaned #"(?s)<[^>]*>"
                               (fn [tag] (str "\n" (tag-token tag) "\n")))]
    (->> (str/split-lines tokenized)
         (map #(str/replace % #"\s+" " "))
         (map str/trim)
         (remove str/blank?)
         (str/join "\n"))))

(defn- report-content
  "The compared form of one produced file."
  [dir rel]
  (let [text (slurp (str (fs/path dir rel)))]
    (if (str/ends-with? rel ".html")
      (normalize-html text)
      text)))

(defn- tree-files
  "Every regular file under dir, relative to it; the golden tree must not
  hide a stale page next to the expected ones."
  [dir]
  (let [dir (fs/path dir)]
    (->> (fs/glob (str dir) "**" {:hidden false})
         (filter fs/regular-file?)
         (map #(str (fs/relativize dir %)))
         sort
         vec)))

(defn- report-mismatches
  "Every way a produced report tree differs from its golden, as printable
  lines. An empty vector is a match."
  [produced golden]
  (let [produced-files (report-files produced)
        expected-files (->> produced-files (map golden-name) sort vec)
        golden-files (tree-files golden)]
    (if (not= expected-files golden-files)
      [(str "produced: " (pr-str produced-files))
       (str "expected: " (pr-str expected-files))
       (str "golden:   " (pr-str golden-files))]
      (vec (for [rel produced-files
                 :let [g (golden-name rel)]
                 :when (not= (report-content produced rel)
                             (slurp (str (fs/path golden g))))]
             (str "differs: " rel " vs " g))))))

(defn- write-golden! [produced golden]
  (when (fs/exists? golden) (fs/delete-tree golden))
  (fs/create-dirs golden)
  (doseq [rel (report-files produced)]
    (let [to (fs/path golden (golden-name rel))]
      (fs/create-dirs (fs/parent to))
      (spit (str to) (report-content produced rel)))))

(defn- check-report-tree!
  "Compare one produced tree with its golden; update rewrites the golden.
  Prints the outcome and returns true when the tree is acceptable."
  [produced golden label update]
  (if update
    (do (write-golden! produced golden)
        (println "generated" label "report tree (Markdown exact, HTML structure)")
        true)
    (let [problems (report-mismatches produced golden)]
      (if (empty? problems)
        (do (println "ok        " label "report tree (Markdown exact, HTML structure)")
            true)
        (do (println "FAIL      " label "report tree"
                     (if (fs/exists? golden) "differs" "is missing")
                     "(run with --update, then review)")
            (doseq [p problems] (println "  " p))
            false)))))

(defn -main
  [& args]
  (u/require-timeout!)
  (let [update (some #(= % "--update") args)
        root (u/repo-root)
        fails (atom 0)]
    (let [n (unit-tests)]
      (when (pos? n)
        (println "bench:test:" n "unit test(s) failed")
        (System/exit 1))
      (println "bench:test: unit tests pass"))
    (let [cases (-> (case*/load-all root) case*/die-on-errors!)
          by-name (into {} (map (fn [c] [(:name c) c]) cases))
          es (entries root)
          tmp (u/temp-dir "bench-test.")
          results (fs/path tmp "results")
          state (atom {:hashes {}})]
      (when (empty? es)
        (println "bench:test: no canned runs under bench/canned") (System/exit 1))
      (doseq [[i {:keys [dir spec]}] (map-indexed vector es)
              :let [c (get by-name (:case spec))
                    _ (validate-entry! c spec)
                    condition (case*/condition-by-name c (:condition spec))
                    res (runner/execute-run
                         {:root root :case c :version (:version spec) :condition condition
                          :run (or (:run spec) 1) :agent "replay" :model "replay"
                          :results-base results
                          :tmp (str (fs/path tmp (str "run-" i)))
                          :state state
                          :extra-env {"BENCH_REPLAY_ENTRY" dir}})
                    produced (u/json-read (fs/path (:run-dir res) "score.json"))
                    expected-file (fs/path dir "expected" "score.json")
                    name (str (:case spec) " " (or (:version spec) "default")
                              " " (:condition spec) " run " (or (:run spec) 1))]]
        (cond
          (not (fs/exists? expected-file))
          (if update
            (do (fs/create-dirs (fs/parent expected-file))
                (spit (str expected-file) (slurp (str (fs/path (:run-dir res) "score.json"))))
                (println "generated" name))
            (do (println "FAIL      " name ": no expected/score.json (run with --update, then review)")
                (swap! fails inc)))
          update
          (do (fs/delete-tree (fs/parent expected-file))
              (fs/create-dirs (fs/parent expected-file))
              (spit (str expected-file) (slurp (str (fs/path (:run-dir res) "score.json"))))
              (println "updated  " name))
          (compare-json expected-file produced)
          (println "ok        " name)
          :else
          (do (println "FAIL      " name)
              (println "  expected:" (pr-str (u/json-read expected-file)))
              (println "  produced:" (pr-str produced))
              (swap! fails inc))))
      (u/json-write (fs/path results "meta.json")
                    {:agent "replay" :model "replay"
                     :concurrency 1
                     :fixture-hashes (:hashes @state)
                     :matrix (mapv (fn [e] {:case (:case (:spec e))
                                            :version (or (:version (:spec e)) "default")
                                            :condition (:condition (:spec e))
                                            :run (or (:run (:spec e)) 1)})
                                   es)})
      (let [index (report/write! root results {:links? false
                                               :package-version "9.9.9"})
            produced (fs/parent index)
            golden (fs/path (u/canned-dir root) "_report")]
        (when-not (check-report-tree! produced golden "golden" update)
          (swap! fails inc)))
      (let [public (fs/path tmp "public")
            _ (report/write-public! root [results] public nil
                                    {:repo-url "https://github.com/just-sultanov/clojure-skills"
                                     :package-version "9.9.9"
                                     :at "2026-12-01T00:00:00Z"})
            golden (fs/path (u/canned-dir root) "_public")]
        (when-not (check-report-tree! public golden "public" update)
          (swap! fails inc)))
      (fs/delete-tree tmp)
      (if (pos? @fails)
        (do (println "bench:test:" @fails "canned run(s) failed") (System/exit 1))
        (do (println "bench:test:" (count es) "canned run(s) pass") (System/exit 0))))))
