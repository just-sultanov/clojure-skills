(ns bench.tester
  "Test the harness, not a skill: the unit suites for ordering, loading and
  scoring, then every canned run under bench/canned replayed through the
  real runner and scorer and compared with its expected score.json, and
  the aggregate report compared with the golden in _report/. No model, no
  key; the same ~/.m2 cache serves the behavior checks.

  --update regenerates expected/score.json and _report/report.md after a
  deliberate change; review the diff before committing it."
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

(defn -main
  [& args]
  (u/require-timeout!)
  (let [update (some #(= % "--update") args)
        root (u/repo-root)
        fails (atom 0)]
    (let [n (unit-tests)]
      (if (pos? n)
        (do (println "bench:test:" n "unit test(s) failed") (System/exit 1))
        (println "bench:test: unit tests pass")))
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
      (let [text (report/write! root results)
            golden (fs/path (u/canned-dir root) "_report" "report.md")]
        (if update
          (do (fs/create-dirs (fs/parent golden))
              (spit (str golden) text)
              (println "generated _report/report.md"))
          (if (and (fs/exists? golden) (= (str/trim (slurp (str golden))) (str/trim text)))
            (println "ok        golden report.md")
            (do (println "FAIL      golden report.md"
                         (if (fs/exists? golden) "differs" "is missing")
                         "(run with --update, then review)")
                (when (fs/exists? golden)
                  (println "--- expected (golden) ---")
                  (println (slurp (str golden)))
                  (println "--- produced ---")
                  (println text))
                (swap! fails inc)))))
      (fs/delete-tree tmp)
      (if (pos? @fails)
        (do (println "bench:test:" @fails "canned run(s) failed") (System/exit 1))
        (do (println "bench:test:" (count es) "canned run(s) pass") (System/exit 0))))))
