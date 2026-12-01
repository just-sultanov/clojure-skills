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
  (let [score (-> (scored "completed" :code {:use {":keys!\\s" {:status "used" :min-version "1.13"}}
                                             :avoid {}})
                  (dissoc :behavior :files))]
    (is (true? (model/assess-claim score "1.13")))
    (is (= [:gate :answer] (map :name (model/checks "1.13" score))))))

(deftest gate-recomputation-handles-old-results
  (is (true? (model/gate-rule-met? "1.12.7" {:status "unused" :min-version "1.13"}))
      "below the minimum the form must stay out")
  (is (false? (model/gate-rule-met? "1.12.7" {:status "used" :min-version "1.13"}))
      "using the form below the minimum is illegal")
  (is (true? (model/gate-rule-met? "1.13.0-alpha11" {:status "used" :min-version "1.13"}))
      "a two-part minimum admits the minor's pre-release")
  (is (false? (model/gate-rule-met? "1.13.0-alpha11" {:status "unused" :min-version "1.13"})))
  (is (false? (model/gate-rule-met? "1.13.0-alpha11" {:status "illegal"})))
  (is (true? (model/gate-rule-met? "1.13" {:status "met" :met true}))
      "the scorer's met key wins when present")
  (is (false? (model/gate-rule-met? "1.13" {:status "used" :met false}))))

(deftest every-use-rule-must-pass
  (let [score (scored "completed"
                      :code {:use {":keys!\\s" {:status "used" :min-version "1.13"}
                                   ":other\\s" {:status "unused" :min-version "1.13"}}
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

(deftest representatives-prefer-the-version-that-shows-both-read-states
  (let [runs [(run "1.12" :control false 1 false false)
              (run "1.12" :control false 2 true true)
              (run "1.12" :auto true 2 true true)
              (run "1.12" :auto false 1 false false)
              (run "1.12" :auto false 3 true true)
              (run "1.13" :forced true 1 true true)
              (run "1.13" :auto true 1 true true)]
        picks (model/representatives runs {:versions ["1.12" "1.13"]})]
    (is (= {:run 2 :version "1.12"} (select-keys (:control picks) [:run :version])))
    (is (= {:run 3 :version "1.12"} (select-keys (:auto-unloaded picks) [:run :version])))
    (is (= {:run 2 :version "1.12"} (select-keys (:auto-loaded picks) [:run :version])))
    (is (= {:run 1 :version "1.13"} (select-keys (:forced picks) [:run :version]))
        "a missing forced run in the preferred version falls back")))

(deftest the-forced-card-uses-the-newest-version
  (let [runs [(run "1.12" :control false 1 true true)
              (run "1.12" :auto true 1 true true)
              (run "1.12" :auto false 1 true true)
              (run "1.12" :forced true 1 true true)
              (run "1.13" :forced true 1 true false)]
        picks (model/representatives runs {:versions ["1.12" "1.13"]})]
    (is (= {:run 1 :version "1.13"} (select-keys (:forced picks) [:run :version]))
        "the newest form is the one the skill must gate")))

(deftest skill-tags-name-the-two-gaps
  (let [auto-miss [(run "1.12" :auto false 1 true true)]
        body-miss [(run "1.12" :auto true 1 true false)]]
    (is (= ["trigger gap"] (map :label (model/skill-tags auto-miss))))
    (is (= ["body gap"] (map :label (model/skill-tags body-miss))))
    (is (= ["no gap measured"]
           (map :label (model/skill-tags [(run "1.12" :auto true 1 true true)]))))))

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
                 :top-p 0.95 :top-k 20
                 :matrix [{:case "gate" :version "1.13" :temperature 1.0}]
                 :at "2026-12-01T00:00:00Z"}))

(defn- fixture! [root]
  (skill-file! root "clojure-versions" "Version facts.")
  (skill-file! root "clojure-style" "Style facts.")
  (doseq [[skill name] [["clojure-versions" "gate"] ["clojure-style" "style"]]]
    (let [dir (fs/path root "bench" "scenarios" skill name)]
      (fs/create-dirs (fs/path dir "fixture"))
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

(deftest the-writer-creates-index-and-skill-pages-with-correct-links
  (let [root (str (fs/create-temp-dir {:prefix "bench-report-links."}))
        cases (fixture! root)
        results (report-root! root)
        qwen (fs/path results "qwen")
        deepseek (fs/path results "deepseek")
        combined-index (report/write-combined! root [qwen deepseek] results cases)
        combined (slurp combined-index)
        skill (slurp (str (fs/path results "skills" "clojure-versions.html")))
        model (slurp (str (fs/path qwen "index.html")))
        model-skill (slurp (str (fs/path qwen "skills" "clojure-versions.html")))]
    (is (fs/exists? combined-index))
    (is (fs/exists? (fs/path results "index.md")))
    (testing "combined overview"
      (is (str/includes? combined "href=\"skills/clojure-versions.html\""))
      (is (str/includes? combined "href=\"qwen/index.html\"")))
    (testing "combined skill page"
      (is (str/includes? skill "href=\"../index.html\""))
      (is (str/includes? skill "href=\"clojure-style.html\""))
      (is (str/includes? skill "href=\"../qwen/runs/gate/1.13/skill/1/answer.md\""))
      (is (str/includes? skill "href=\"../../../.apm/skills/clojure-versions/SKILL.md\""))
      (is (str/includes? skill "href=\"../../scenarios/clojure-versions/gate/case.edn\"")))
    (testing "per-model overview"
      (is (str/includes? model "href=\"../index.html\""))
      (is (str/includes? model "href=\"skills/clojure-versions.html\""))
      (is (str/includes? model "href=\"../../../.apm/skills/clojure-versions/SKILL.md\""))
      (is (str/includes? model "href=\"../../scenarios/clojure-versions/gate/case.edn\"")))
    (testing "per-model skill page"
      (is (str/includes? model-skill "href=\"../index.html\""))
      (is (str/includes? model-skill "href=\"../../skills/clojure-versions.html\""))
      (is (str/includes? model-skill "href=\"../runs/gate/1.13/skill/1/answer.md\""))
      (is (str/includes? model-skill "href=\"../../../../.apm/skills/clojure-versions/SKILL.md\""))
      (is (str/includes? model-skill "href=\"../../../scenarios/clojure-versions/gate/case.edn\"")))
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
    (let [page (slurp (str (fs/path qwen "skills" "clojure-versions.html")))]
      (is (str/includes? page "&lt;script&gt;alert(1)&lt;/script&gt;"))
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
    (let [combined (slurp (str (fs/path results "skills" "clojure-versions.html")))
          page (slurp (str (fs/path qwen "skills" "clojure-versions.html")))]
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
    (let [page (slurp (str (fs/path qwen "skills" "clojure-versions.html")))]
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

(deftest report-args-select-merge
  (is (= {:merge? true :paths ["a"]} (#'report/parse-report-args ["--merge" "a"])))
  (is (= {:merge? false :paths ["a" "b"]} (#'report/parse-report-args ["a" "b"])))
  (is (thrown? Exception (#'report/parse-report-args ["--bogus"]))))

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
    (is (str/includes? (slurp index) "Do the skills load themselves?"))
    (is (not (fs/exists? stale)))
    (is (fs/exists? (fs/path qwen "skills" "clojure-versions.html")))))
