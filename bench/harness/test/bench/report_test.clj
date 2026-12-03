(ns bench.report-test
  (:require [babashka.fs :as fs]
            [bench.report :as report]
            [bench.report.html :as html]
            [bench.report.model :as model]
            [bench.util :as u]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]))

(defn- scored
  [outcome & {:as overrides}]
  (merge {:outcome outcome
          :skill-loaded true
          :behavior [{:pass true :command "clojure -M check.clj"}]
          :code {:use {} :avoid {}}
          :answer {:pass true}
          :files {"deps.edn" {:identical true}}}
         overrides))

(deftest a-claim-pass-needs-a-completed-run-and-every-present-check
  (is (true? (model/assess-claim (scored "completed") "1.13.0-alpha11")))
  (is (false? (model/assess-claim (scored "timeout") "1.13.0-alpha11"))
      "a timeout is a failed attempt")
  (is (false? (model/assess-claim (scored "completed" :behavior [{:pass false}])
                                  "1.13.0-alpha11"))
      "one failed check fails the claim")
  (is (nil? (model/assess-claim {:outcome "completed"} "1.13"))
      "no check means the claim cannot be assessed"))

(deftest a-missing-check-is-not-a-failure
  (let [score (-> (scored "completed" :code {:use {":keys!\\s" {:status "used"
                                                                :min-version "1.13"
                                                                :met true}}
                                             :avoid {}})
                  (dissoc :behavior :files))]
    (is (true? (model/assess-claim score "1.13")))
    (is (= [:gate :answer] (map :name (model/checks "1.13" score))))))

(deftest gate-met-comes-from-the-scorer
  (is (true? (model/gate-rule-met? "1.13" {:met true})))
  (is (false? (model/gate-rule-met? "1.13" {:met false})))
  (is (false? (model/gate-rule-met? "1.13" {:status "used" :min-version "1.13"}))
      "a score without met is not a pass"))

(deftest every-use-rule-must-pass
  (let [score (scored "completed"
                      :code {:use {":keys!\\s" {:status "used" :min-version "1.13" :met true}
                                   ":other\\s" {:status "unused" :min-version "1.13" :met false}}
                             :avoid {}})]
    (is (false? (model/assess-claim score "1.13.0-alpha11")))
    (is (= [:gate] (:failed (model/evaluate {:version "1.13.0-alpha11"
                                             :score score}))))))

(defn- run
  [version arm loaded n completed? claim]
  {:version version :arm arm :loaded loaded :run n
   :completed? completed?
   :claim claim
   :checks (when (some? claim) [{:name :answer :ok claim}])
   :failed (if (false? claim) [:answer] [])})

(deftest skill-tags-name-the-verdict-and-the-trigger
  (let [auto-miss [(run "1.12" :auto false 1 true true)]
        body-miss [(run "1.12" :auto true 1 true false)
                   (run "1.12" :control false 1 true true)]
        works [(run "1.12" :auto true 1 true true)
               (run "1.12" :control false 1 true false)]]
    (is (= ["never loads" "provisional"] (map :label (model/skill-tags auto-miss))))
    (is (= ["body gap" "provisional"] (map :label (model/skill-tags body-miss))))
    (is (= ["works when loaded" "provisional"]
           (map :label (model/skill-tags works))))))

(deftest a-verdict-is-decided-from-counts
  (is (= :untested (:kind (model/verdict []))))
  (is (= :never-loaded
         (:kind (model/verdict [(run "1.12" :auto false 1 true true)]))))
  (is (= :body-gap
         (:kind (model/verdict [(run "1.12" :auto true 1 true false)]))))
  (is (= :no-effect
         (:kind (model/verdict [(run "1.12" :auto true 1 false true)
                                (run "1.12" :control false 1 true true)])))
      "control matching the loaded arm names no measured effect")
  (is (= :works
         (:kind (model/verdict [(run "1.12" :auto true 1 true true)
                                (run "1.12" :control false 1 true false)]))))
  (is (= :no-control
         (:kind (model/verdict [(run "1.12" :auto true 1 true true)])))
      "an effect needs control runs")
  (is (true? (:provisional? (model/verdict [(run "1.12" :auto true 1 true true)
                                            (run "1.12" :control false 1 true false)]))))
  (is (false? (:provisional? (model/verdict
                              (concat (repeat 3 (run "1.12" :auto true 1 true true))
                                      (repeat 3 (run "1.12" :control false 1 false false))))))
      "three attempts per compared arm are not provisional")
  (is (= "100" (model/points 1 1 0 1)))
  (is (= "-100" (model/points 0 1 1 1))))

(deftest a-loaded-timeout-is-not-a-body-gap
  (let [timeout (assoc (run "1.13" :auto true 1 false false)
                       :score {:outcome "timeout"})
        pass (assoc (run "1.13" :auto true 2 true true)
                    :score {:outcome "completed"})
        control (assoc (run "1.13" :control false 1 true true)
                       :score {:outcome "completed"})
        v (model/verdict [timeout pass control])]
    (is (= :timeout-limited (:kind v)))
    (is (= "timeout-limited" (:label v)))
    (is (= "warn" (:kind (model/verdict-tag v))))
    (is (= ["timeout-limited" "provisional"]
           (map :label (model/skill-tags [timeout pass control]))))
    (is (= :body-gap
           (:kind (model/verdict [timeout
                                  (assoc (run "1.13" :auto true 3 false false)
                                         :score {:outcome "completed"})
                                  pass control])))
        "a completed check miss beside a timeout is still a body gap")
    (is (= :body-gap
           (:kind (model/verdict [(assoc (run "1.13" :auto true 1 false false)
                                         :score {:outcome "error"})
                                  control])))
        "an error is not a timeout")))

(deftest gate-stats-count-status-by-version-and-arm
  (let [rule ":keys!\\s"
        mk (fn [version arm status]
             {:version version :arm arm :completed? true
              :score {:code {:use {rule {:status status}}}}})
        rows (model/gate-stats
              [(mk "1.12" :auto "illegal")
               (mk "1.12" :control "unused")
               (mk "1.13" :auto "used")]
              {:code {:use {rule {:min-version "1.13"}}}}
              ["1.12" "1.13"])]
    (is (= 1 (get-in (first rows) [:auto :illegal]))
        "an illegal use on an old version is the gate violation")
    (is (= 1 (get-in (first rows) [:control :unused])))
    (is (= 1 (get-in (second rows) [:auto :used])))
    (is (= 0 (get-in (second rows) [:auto :illegal])))))

(deftest check-stats-split-completed-runs-by-arm-and-loaded
  (let [runs [(assoc (run "1.13" :auto true 1 true true)
                     :checks [{:name :gate :ok true} {:name :answer :ok false}])
              (assoc (run "1.13" :auto false 1 true true)
                     :checks [{:name :gate :ok false}])
              (assoc (run "1.13" :forced true 1 true true)
                     :checks [{:name :gate :ok true}])]
        stats (model/check-stats runs)]
    (is (= {:n 2 :pass 1} (get-in stats [:gate :auto])))
    (is (= {:n 1 :pass 1} (get-in stats [:gate :forced])))
    (is (= {:n 1 :pass 1} (get-in stats [:gate :loaded]))
        "only an automatic run that read the skill counts in the loaded split")
    (is (= {:n 1 :pass 0} (get-in stats [:answer :auto])))
    (is (nil? (get-in stats [:gate :control]))
        "an arm with no completed run is absent, not a zero denominator")))

(deftest loaded-split-appears-only-when-a-completed-run-missed-the-skill
  (is (false? (model/loaded-split? [(run "1.12" :auto true 1 true true)]))
      "all completed with-skill runs read the skill")
  (is (true? (model/loaded-split? [(run "1.12" :auto false 1 true true)]))
      "a completed run that did not read the skill separates the split")
  (is (false? (model/loaded-split? [(run "1.12" :auto false 1 false true)]))
      "an incomplete run carries no check evidence"))

(deftest diff-stats-counts-changed-files-and-lines
  (is (= {:files ["src/a.clj"] :added 2 :removed 1}
         (model/diff-stats
          "--- a/src/a.clj\n+++ b/src/a.clj\n@@ -1 +1,2 @@\n-old\n+new\n+more\n")))
  (is (nil? (model/diff-stats "")))
  (is (nil? (model/diff-stats nil))))

(deftest summarize-adds-claim-counts-without-removing-old-keys
  (let [runs [(model/evaluate {:case "c" :version "1.13" :condition "skill" :run 1
                               :score (scored "completed")})
              (model/evaluate {:case "c" :version "1.13" :condition "skill" :run 2
                               :score (scored "timeout")})]
        [cell] (report/summarize runs)]
    (is (= 2 (:runs cell)))
    (is (= 1 (:completed cell)))
    (is (= 1 (:claim-passes cell)))
    (is (= 2 (:claim-assessed cell)))
    (is (= 2 (:skill-loaded cell)))
    (is (contains? cell :code))))

;; --- writer and links ---------------------------------------------------

(defn- skill-file! [root skill description]
  (let [dir (fs/path root ".apm" "skills" skill)]
    (fs/create-dirs dir)
    (spit (str (fs/path dir "SKILL.md"))
          (str "---\nname: " skill "\ndescription: " description "\n---\n"))))

(defn- case-def [root skill name]
  {:name name :skill skill :claim "A claim." :reading "What to look for."
   :prompt "Do `src/task/core.clj`."
   :dir (str (fs/path root "bench" "scenarios" skill name))
   :versions ["1.13"] :runs 1 :temperature 1.0
   :vignette {:title "Same task, two versions"
              :description "The version picks the form."
              :snippets [{:version "1.12" :caption "manual check"
                          :file "vignette.clj"}]}
   :conditions [{:name "noskill" :skills []}
                {:name "skill" :skills [skill]}
                {:name "forced" :skills [skill] :prompt-prefix "/x "}]})

(defn- write-run!
  [dir case-name skill condition n answer & {:keys [score]}]
  (let [run-dir (fs/path dir "runs" case-name "1.13" condition (str n))]
    (fs/create-dirs run-dir)
    (u/json-write (fs/path run-dir "score.json")
                  (or score
                      {:case case-name :skill skill :version "1.13"
                       :condition condition :run n :mode "sampling"
                       :outcome "completed" :skill-loaded (= condition "skill")
                       :skills-read (if (= condition "skill") [skill] [])
                       :behavior [{:pass true :command "clojure -M check.clj"}]
                       :code {:use {} :avoid {}}
                       :answer {:pass true}
                       :files {"deps.edn" {:identical true}}}))
    (spit (str (fs/path run-dir "answer.md")) answer)
    (spit (str (fs/path run-dir "diff.patch")) "diff --git a/x b/x\n")))

(defn- model! [dir label]
  (fs/create-dirs dir)
  (u/json-write (fs/path dir "meta.json")
                {:agent "pi" :agent-version "1.7.0" :model label
                 :harness-commit "abc1234" :concurrency 1
                 :top-p 0.95 :top-k 20
                 :matrix [{:case "gate" :version "1.13" :temperature 1.0}]
                 :at "2026-12-01T00:00:00Z"}))

(defn- fixture! [root]
  (skill-file! root "clojure-versions" "Version facts.")
  (skill-file! root "clojure-style" "Style facts.")
  (doseq [[skill name] [["clojure-versions" "gate"] ["clojure-style" "style"]]]
    (let [dir (fs/path root "bench" "scenarios" skill name)]
      (fs/create-dirs (fs/path dir "fixture"))
      (spit (str (fs/path dir "fixture" "vignette.clj")) "(ns vignette)\n")
      (spit (str (fs/path dir "readme.md")) "readme\n")))
  {"gate" (case-def root "clojure-versions" "gate")
   "style" (case-def root "clojure-style" "style")})

(defn- report-root! [root]
  (let [results (fs/path root "bench" "results")
        qwen (fs/path results "qwen")
        deepseek (fs/path results "deepseek")]
    (model! qwen "qwen3.8-27b")
    (model! deepseek "deepseek-v4.1-flash-1017")
    (write-run! qwen "gate" "clojure-versions" "skill" 1 "qwen gate")
    (write-run! qwen "style" "clojure-style" "skill" 1 "qwen style")
    (write-run! deepseek "gate" "clojure-versions" "skill" 1 "deepseek gate")
    results))

(deftest the-writer-creates-index-skill-and-task-pages-with-correct-links
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-links."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        deepseek (fs/path results "deepseek")
        combined-index (report/write-combined! root [qwen deepseek] results cases)
        combined (slurp combined-index)
        skill (slurp (str (fs/path results "skills" "clojure-versions.html")))
        task (slurp (str (fs/path results "skills" "clojure-versions" "gate.html")))
        model (slurp (str (fs/path qwen "index.html")))
        model-skill (slurp (str (fs/path qwen "skills" "clojure-versions.html")))
        model-task (slurp (str (fs/path qwen "skills" "clojure-versions" "gate.html")))]
    (is (fs/exists? combined-index))
    (is (fs/exists? (fs/path results "index.md")))
    (is (fs/exists? (fs/path results "skills" "clojure-versions" "gate.html")))
    (testing "combined overview"
      (is (str/includes? combined "href=\"skills/clojure-versions.html\""))
      (is (str/includes? combined "href=\"qwen/index.html\""))
      (is (str/includes? combined "Harness commit abc1234 on 2026-12-01"))
      (is (str/includes? (slurp (str (fs/path results "index.md")))
                         "Measured from harness commit abc1234 on 2026-12-01")))
    (testing "combined skill page"
      (is (str/includes? skill "href=\"../index.html\""))
      (is (str/includes? skill "href=\"clojure-style.html\""))
      (is (str/includes? skill "href=\"clojure-versions/gate.html\""))
      (is (str/includes? skill "href=\"../../../.apm/skills/clojure-versions/SKILL.md\""))
      (is (not (str/includes? skill "runs/gate/1.13/skill/1/answer.md"))
          "run artifacts live on the task page"))
    (testing "combined task page"
      (is (str/includes? task "href=\"../../index.html\""))
      (is (str/includes? task "href=\"../clojure-versions.html\""))
      (is (str/includes? task "href=\"../../qwen/runs/gate/1.13/skill/1/answer.md\""))
      (is (str/includes? task "href=\"../../../scenarios/clojure-versions/gate/case.edn\""))
      (is (str/includes? task "Same task, two versions"))
      (is (str/includes? task "(ns vignette)")))
    (testing "per-model overview"
      (is (str/includes? model "href=\"../index.html\""))
      (is (str/includes? model "href=\"skills/clojure-versions.html\""))
      (is (not (str/includes? model ".apm/skills/clojure-versions/SKILL.md"))
          "source links live on the skill and task pages")
      (is (not (str/includes? model "scenarios/clojure-versions/gate/case.edn"))))
    (testing "per-model skill page"
      (is (str/includes? model-skill "href=\"../index.html\""))
      (is (str/includes? model-skill "href=\"../../index.html\""))
      (is (str/includes? model-skill "href=\"clojure-versions/gate.html\""))
      (is (str/includes? model-skill "href=\"../../../../.apm/skills/clojure-versions/SKILL.md\""))
      (is (not (str/includes? model-skill "runs/gate/1.13/skill/1/answer.md"))))
    (testing "per-model task page"
      (is (str/includes? model-task "href=\"../../index.html\""))
      (is (str/includes? model-task "href=\"../../../index.html\""))
      (is (str/includes? model-task "href=\"../clojure-versions.html\""))
      (is (str/includes? model-task "href=\"../../runs/gate/1.13/skill/1/answer.md\""))
      (is (str/includes? model-task "href=\"../../../../scenarios/clojure-versions/gate/case.edn\"")))
    (testing "a model without a skill run gets no empty page or dead link"
      (is (not (fs/exists? (fs/path deepseek "skills" "clojure-style.html"))))
      (let [style (slurp (str (fs/path results "skills" "clojure-style.html")))]
        (is (not (str/includes? style "deepseek/skills/clojure-style.html")))))))

(deftest html-escapes-model-output-and-has-no-external-assets
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-escape."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")]
    (write-run! qwen "gate" "clojure-versions" "skill" 1
                "<script>alert(1)</script> \"quoted\" [x](javascript:alert(1))")
    (report/write-combined! root [(fs/path results "qwen") (fs/path results "deepseek")]
                            results cases)
    (let [page (slurp (str (fs/path qwen "skills" "clojure-versions" "gate.html")))]
      (is (str/includes? page "&lt;script"))
      (is (not (str/includes? page "<script>alert(1)</script>")))
      (is (str/includes? page "&quot;quoted&quot;"))
      (is (not (str/includes? page "javascript:")))
      (is (not (str/includes? page "<link")))
      (is (not (str/includes? page "<img")))
      (is (not (str/includes? page "@import")))
      (is (not (str/includes? page "http://")))
      (is (not (str/includes? page "https://"))))))

(deftest the-ledger-carries-filter-data-attributes
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-filters."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")]
    (report/write-combined! root [qwen (fs/path results "deepseek")] results cases)
    (let [combined (slurp (str (fs/path results "skills" "clojure-versions" "gate.html")))
          page (slurp (str (fs/path qwen "skills" "clojure-versions" "gate.html")))]
      (is (str/includes? combined "data-model=\"qwen\"")
          "the combined page filters by the model directory")
      (is (str/includes? page "data-model=\"qwen3.8-27b\"")
          "a per-model page filters by its label")
      (is (str/includes? page "data-arm=\"auto\""))
      (is (str/includes? page "data-loaded=\"yes\""))
      (is (str/includes? page "id=\"filter-count\""))
      (is (str/includes? page "data-group=\"arm\"")))))

(deftest a-single-model-root-uses-the-model-label
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-single."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")]
    (report/write! root qwen {:cases cases})
    (let [page (slurp (str (fs/path qwen "skills" "clojure-versions" "gate.html")))]
      (is (str/includes? page "data-model=\"qwen3.8-27b\""))
      (is (not (str/includes? page "data-model=\"qwen\""))))))

(deftest rewriting-removes-stale-skill-pages-but-keeps-runs
  (let [root (fs/create-temp-dir {:prefix "bench-report-stale."})
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        stale (fs/path qwen "skills" "removed.html")
        old-report (fs/path qwen "report.md")
        old-combined (fs/path qwen "combined.md")]
    (report/write! root qwen {:cases cases})
    (spit (str stale) "old")
    (spit (str old-report) "old")
    (spit (str old-combined) "old")
    (report/write! root qwen {:cases cases})
    (is (not (fs/exists? stale)))
    (is (not (fs/exists? old-report)) "the old report name is cleaned up")
    (is (not (fs/exists? old-combined)) "the old combined name is cleaned up")
    (is (fs/exists? (fs/path qwen "runs" "gate" "1.13" "skill" "1" "score.json")))
    (is (fs/exists? (fs/path qwen "meta.json")))
    (is (fs/exists? (fs/path qwen "summary.json")))))

(deftest a-public-report-drops-answers-artifacts-and-local-links
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-public."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        target (fs/path root "docs")
        _ (write-run! qwen "gate" "clojure-versions" "skill" 1 "SECRET MODEL ANSWER")
        index (report/write-public! root [qwen (fs/path results "deepseek")] target
                                    cases
                                    {:repo-url "https://github.com/example/repo"
                                     :at "2026-12-01T00:00:00Z"})
        index-html (slurp index)
        skill (slurp (str (fs/path target "skills" "clojure-versions.html")))
        task (slurp (str (fs/path target "skills" "clojure-versions" "gate.html")))
        md (slurp (str (fs/path target "index.md")))]
    (doseq [page [index-html skill task md]]
      (is (not (str/includes? page "SECRET MODEL ANSWER"))
          "a public page never carries a model answer")
      (is (not (str/includes? page "answer.md")))
      (is (not (str/includes? page "transcript.jsonl")))
      (is (not (str/includes? page "events.jsonl")))
      (is (not (str/includes? page "score.json"))))
    (is (str/includes? skill
                       "https://github.com/example/repo/blob/main/.apm/skills/clojure-versions/SKILL.md"))
    (is (not (str/includes? index-html ".apm/skills/clojure-versions/SKILL.md"))
        "the overview leaves source links to the skill page")
    (is (str/includes? task
                       "https://github.com/example/repo/blob/main/bench/scenarios/clojure-versions/gate/case.edn"))
    (is (str/includes? task
                       "https://github.com/example/repo/blob/main/bench/scenarios/clojure-versions/gate/readme.md"))
    (is (str/includes? skill
                       "apm install example/repo --skill clojure-versions --target agent-skills"))
    (is (str/includes? skill "href=\"clojure-versions/gate.html\""))
    (is (not (str/includes? index-html "href=\"../"))
        "a public page never links outside the published tree")
    (is (not (str/includes? (slurp (str (fs/path target "summary.json")))
                            "SECRET MODEL ANSWER")))
    (is (fs/exists? (fs/path target "summary.json")))
    (is (fs/exists? (fs/path target "skills" "clojure-versions" "gate.html")))
    (is (not (fs/exists? (fs/path target "runs"))))
    (is (= 4 (count (fs/list-dir (fs/path target "skills")))))))

(deftest a-public-target-must-not-be-a-results-directory
  (let [root (str (fs/create-temp-dir {:prefix "bench-public-guard."}))
        _ (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        other (fs/path root "other")
        site (fs/path root "site")]
    (is (some? (report/public-target-error root [qwen] qwen)))
    (is (some? (report/public-target-error root [qwen] root)))
    (is (nil? (report/public-target-error root [qwen] (fs/path root "docs"))))
    (fs/create-dirs other)
    (spit (str (fs/path other "notes.md")) "not a report")
    (is (some? (report/public-target-error root [qwen] other))
        "a non-empty directory that is not a report is refused")
    (fs/create-dirs site)
    (spit (str (fs/path site ".nojekyll")) "")
    (is (nil? (report/public-target-error root [qwen] site))
        "a Pages marker does not stop the first report")))

(deftest report-args-select-merge
  (is (= {:merge? true :paths ["a"]} (#'report/parse-report-args ["--merge" "a"])))
  (is (= {:merge? false :paths ["a" "b"]} (#'report/parse-report-args ["a" "b"])))
  (is (= {:merge? false :paths [] :public "docs"}
         (#'report/parse-report-args ["--public" "docs"])))
  (is (thrown? Exception (#'report/parse-report-args ["--bogus"])))
  (is (thrown? Exception (#'report/parse-report-args ["--public"]))))

(deftest merge-accepts-a-parent-of-per-model-directories
  (let [root (fs/create-temp-dir {:prefix "bench-merge."})
        parent (fs/path root "results")
        a (fs/path parent "a")
        b (fs/path parent "b")]
    (fs/create-dirs (fs/path a "runs"))
    (fs/create-dirs (fs/path b "runs"))
    (is (= [a b] (report/expand-dirs [parent])))
    (is (= [a] (report/expand-dirs [a])))
    (is (= [] (report/expand-dirs [(fs/path root "missing")])))))

(deftest reading-falls-back-to-the-checks
  (is (= "A pass needs the behavior command and the answer regex."
         (#'html/reading-of {:behavior [["clojure" "-M" "check.clj"]]
                             :answer {:any ["1\\.13"]}})))
  (is (= "A pass needs every check the task defines."
         (#'html/reading-of {}))))

(deftest links-encode-spaces-and-unicode
  (is (= "skills/a%20b.html" (html/url-path "skills/a b.html")))
  (is (= "skills/%D1%84.html" (html/url-path "skills/ф.html"))))

(deftest a-combined-root-may-be-the-model-root
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-same."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        _ (report/write! root qwen {:cases cases})
        stale (fs/path qwen "skills" "stale.html")
        _ (spit (str stale) "old")
        index (report/write-combined! root [qwen] qwen cases)]
    (is (str/includes? (slurp index) "Did the skill load"))
    (is (not (fs/exists? stale)))
    (is (fs/exists? (fs/path qwen "skills" "clojure-versions.html")))))

(deftest a-report-discloses-later-reruns
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-rerun."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        meta-file (fs/path qwen "meta.json")]
    (u/json-write meta-file
                  (assoc (u/json-read meta-file)
                         :reruns [{:at "2026-12-02T00:00:00Z"
                                   :harness-commit "abc"
                                   :dirty false
                                   :agent-version "1.7.0"
                                   :cells [{:case "gate" :version "1.13"
                                            :condition "skill"}]}]))
    (report/write! root qwen {:cases cases})
    (let [index (slurp (str (fs/path qwen "index.html")))
          task (slurp (str (fs/path qwen "skills" "clojure-versions" "gate.html")))
          other (slurp (str (fs/path qwen "skills" "clojure-style" "style.html")))
          md (slurp (str (fs/path qwen "index.md")))]
      (is (str/includes? index "Later reruns replaced 1 cell"))
      (is (str/includes? task "includes reruns"))
      (is (not (str/includes? other "includes reruns"))
          "only the task with a rerun cell carries the badge")
      (is (str/includes? md "Later reruns replaced 1 cell")))))
