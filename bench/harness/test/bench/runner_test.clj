(ns bench.runner-test
  (:require [babashka.fs :as fs]
            [bench.runner :as runner]
            [bench.util :as u]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]))

(deftest overrides-are-validated-before-the-matrix
  (is (nil? (runner/overrides-error nil nil)))
  (is (nil? (runner/overrides-error 1 0.0)))
  (is (string? (runner/overrides-error 0 nil)) "no run would be selected")
  (is (string? (runner/overrides-error -2 nil)))
  (is (string? (runner/overrides-error nil -0.5)))
  (testing "a temperature of zero is the gate mode, not an error"
    (is (nil? (runner/overrides-error nil 0.0)))))

(deftest a-merge-needs-an-out-directory
  (is (nil? (runner/merge-error false nil)))
  (is (nil? (runner/merge-error false "bench/results/qwen")))
  (is (nil? (runner/merge-error true "bench/results/qwen")))
  (is (string? (runner/merge-error true nil))
      "--merge without --out would have no per-model siblings")
  (is (string? (runner/merge-error true ""))))

(deftest concurrency-is-a-positive-integer
  (is (nil? (runner/concurrency-error nil)) "the default is sequential")
  (is (nil? (runner/concurrency-error 1)))
  (is (nil? (runner/concurrency-error 4)))
  (is (string? (runner/concurrency-error 0)))
  (is (string? (runner/concurrency-error -2))))

(deftest the-concurrency-option-parses
  (is (= 4 (:concurrency (#'runner/parse-args ["--concurrency" "4"]))))
  (is (nil? (:concurrency (#'runner/parse-args []))))
  (is (thrown? Exception (#'runner/parse-args ["--concurrency" "many"]))))

(deftest the-model-label-option-parses
  (is (= "local/qwen3.8-27b"
         (get-in (#'runner/parse-args ["--model" "qwen3.8-27b"
                                       "--label" "local/qwen3.8-27b"])
                 [:opts "--label"])))
  (is (nil? (get-in (#'runner/parse-args ["--model" "qwen3.8-27b"])
                    [:opts "--label"]))))

(deftest a-concurrent-matrix-runs-every-entry
  (let [seen (atom [])]
    (#'runner/run-matrix (range 5) 2 (fn [i entry] (swap! seen conj [i entry])))
    (is (= 5 (count @seen)))
    (is (= (set (range 5)) (set (map first @seen))))))

(deftest sampling-keeps-the-defaults-and-applies-the-overrides
  (is (= {:top-p 0.95 :top-k 20} (runner/sampling)))
  (is (= {:top-p 0.5 :top-k 20} (runner/sampling :top-p 0.5)))
  (is (= {:top-p 0.95 :top-k 5} (runner/sampling :top-k 5))))

(deftest only-a-results-directory-is-replaced
  (let [root (str (fs/create-temp-dir {:prefix "bench-out."}))
        default (fs/path root "bench" "results")
        model (fs/path default "qwen")]
    (is (true? (runner/replaceable-results? default default)) "the default directory")
    (is (true? (runner/replaceable-results? default (fs/path root "new"))) "absent")
    (fs/create-dirs default)
    (is (true? (runner/replaceable-results? default default)) "bench/results may hold the combined report alone")
    (fs/create-dirs model)
    (is (false? (runner/replaceable-results? default root)) "--out . must not delete the checkout")
    (is (false? (runner/replaceable-results? default (fs/path root "bench"))) "--out bench must not delete the tooling")
    (fs/create-dirs (fs/path model "runs"))
    (is (true? (runner/replaceable-results? default model)) "a previous results directory is replaced")))

(deftest a-file-is-not-a-results-directory
  (let [root (str (fs/create-temp-dir {:prefix "bench-out-file."}))
        default (fs/path root "bench" "results")
        file (fs/path root "notes.md")]
    (spit (str file) "x")
    (is (false? (runner/replaceable-results? default file))
        "--out a file is refused instead of throwing")))

(deftest a-dirty-tree-is-recorded
  (let [root (str (fs/create-temp-dir {:prefix "bench-dirty."}))
        file (fs/path root "tracked.txt")]
    (spit (str file) "a\n")
    (u/run-cmd ["git" "init" "-q"] {:dir root})
    (u/run-cmd ["git" "add" "tracked.txt"] {:dir root})
    (u/run-cmd ["git" "-c" "user.email=bench@example.com" "-c" "user.name=bench"
                "commit" "-qm" "init"] {:dir root})
    (is (false? (runner/dirty? root)))
    (spit (str file) "b\n")
    (is (true? (runner/dirty? root)))))

(deftest generated-build-output-is-not-in-the-diff
  (let [pristine (str (fs/create-temp-dir {:prefix "bench-diff-a."}))
        work (str (fs/create-temp-dir {:prefix "bench-diff-b."}))]
    (fs/create-dirs (fs/path pristine "src"))
    (fs/create-dirs (fs/path work "src"))
    (spit (str (fs/path pristine "src" "a.clj")) "(ns a)\n")
    (spit (str (fs/path work "src" "a.clj")) "(ns a)\n(edited)\n")
    (fs/create-dirs (fs/path work "target" "classes"))
    (spit (str (fs/path work "target" "classes" "A.class")) "binary\n")
    (let [text (#'runner/diff-patch pristine work)]
      (is (str/includes? text "src/a.clj"))
      (is (not (str/includes? text "target/classes"))
          "target/ is generated output, not agent work"))))

;; --- selected reruns ----------------------------------------------------

(defn- rerun-entry [case-name version condition run temperature]
  {:case {:name case-name :skill "demo" :temperature temperature}
   :version version
   :condition {:name condition :skills []}
   :run run})

(defn- stored-entry [case-name version condition run temperature]
  {:case case-name :version version :condition condition
   :run run :temperature temperature})

(deftest the-case-option-narrows-the-matrix
  (is (= #{"gate-config" "review-trap"}
         (:case-set (#'runner/parse-args ["--case" "gate-config,review-trap"]))))
  (is (= #{"gate-config" "review-trap"}
         (:case-set (#'runner/parse-args ["--case" "gate-config"
                                          "--case" "review-trap"])))
      "--case is repeatable as well as comma-separated")
  (is (nil? (:case-set (#'runner/parse-args [])))))

(deftest a-rerun-needs-an-existing-results-directory
  (let [root (fs/create-temp-dir {:prefix "bench-rerun-target."})
        missing (fs/path root "missing")
        empty (fs/path root "empty")
        no-meta (fs/path root "no-meta")
        ok (fs/path root "ok")]
    (fs/create-dirs empty)
    (fs/create-dirs (fs/path no-meta "runs"))
    (fs/create-dirs ok)
    (spit (str (fs/path ok "meta.json")) "{}")
    (is (string? (runner/rerun-target-error missing)))
    (is (string? (runner/rerun-target-error empty)))
    (is (str/includes? (runner/rerun-target-error no-meta) "meta.json"))
    (is (nil? (runner/rerun-target-error ok)))))

(deftest a-rerun-must-match-the-stored-experiment
  (let [stored {:model "m" :agent "pi" :label "local/m"
                :top-p 0.95 :top-k 20 :concurrency 1}
        opts {:model "m" :agent "pi" :label "local/m"
              :sampling {:top-p 0.95 :top-k 20} :concurrency 1}]
    (is (nil? (runner/rerun-identity-error opts stored)))
    (is (nil? (runner/rerun-identity-error (assoc opts :label nil) stored))
        "omitting --label keeps the stored label")
    (is (string? (runner/rerun-identity-error (assoc opts :model "other") stored)))
    (is (string? (runner/rerun-identity-error (assoc opts :agent "claude") stored)))
    (is (string? (runner/rerun-identity-error (assoc opts :label "other/m") stored)))
    (is (string? (runner/rerun-identity-error
                  (assoc opts :sampling {:top-p 0.5 :top-k 20}) stored)))
    (is (string? (runner/rerun-identity-error
                  (assoc opts :sampling {:top-p 0.95 :top-k 5}) stored)))
    (is (string? (runner/rerun-identity-error (assoc opts :concurrency 2) stored)))))

(deftest a-rerun-replaces-whole-cells-that-exist-in-the-stored-matrix
  (let [stored [(stored-entry "gate" "1.13" "noskill" 1 1.0)
                (stored-entry "gate" "1.13" "noskill" 2 1.0)
                (stored-entry "gate" "1.13" "skill" 1 1.0)]
        entries [(rerun-entry "gate" "1.13" "noskill" 1 1.0)
                 (rerun-entry "gate" "1.13" "noskill" 2 1.0)]]
    (is (nil? (runner/rerun-selection-error stored entries)))
    (is (string? (runner/rerun-selection-error
                  stored (conj entries (rerun-entry "gate" "1.13" "noskill" 3 1.0))))
        "a different sample size is a new experiment")
    (is (string? (runner/rerun-selection-error
                  stored [(rerun-entry "gate" "1.13" "missing" 1 1.0)])))
    (is (string? (runner/rerun-selection-error
                  stored (map #(assoc-in % [:case :temperature] 0.5) entries)))
        "a changed temperature is a new experiment")))

(deftest a-rerun-refuses-a-changed-fixture
  (let [entries [(rerun-entry "gate" "1.13" "noskill" 1 1.0)]]
    (is (nil? (runner/rerun-fixture-error {"gate/1.13" "aaa"}
                                          {"gate/1.13" "aaa"} entries)))
    (is (nil? (runner/rerun-fixture-error {(keyword "gate/1.13") "aaa"}
                                          {"gate/1.13" "aaa"} entries))
        "JSON object keys read back as keywords")
    (is (string? (runner/rerun-fixture-error {"gate/1.13" "aaa"}
                                             {"gate/1.13" "bbb"} entries)))
    (is (string? (runner/rerun-fixture-error {} {"gate/1.13" "aaa"} entries))
        "a stored meta without the hash cannot prove the fixture is unchanged")))

(deftest a-rerun-merges-the-matrix-and-records-itself
  (let [stored [(stored-entry "gate" "1.13" "noskill" 1 1.0)
                (stored-entry "gate" "1.13" "noskill" 2 1.0)
                (stored-entry "gate" "1.13" "skill" 1 1.0)]
        entries [(rerun-entry "gate" "1.13" "noskill" 1 1.0)
                 (rerun-entry "gate" "1.13" "noskill" 2 1.0)]
        merged (runner/merge-matrix stored entries)
        meta (runner/rerun-meta {:at "2026-12-01T00:00:00Z"
                                 :model "m"
                                 :matrix stored}
                                entries
                                {:at "2026-12-02T00:00:00Z"
                                 :harness-commit "abc"
                                 :dirty false
                                 :agent-version "1.7.0"
                                 :hashes {"gate/1.13" "aaa"}})]
    (is (= 3 (count merged)))
    (is (= ["noskill" "noskill" "skill"] (map :condition merged))
        "the replaced cell keeps its place; unselected entries keep their order")
    (is (= 1 (count (filter #(= "skill" (:condition %)) merged))))
    (is (= "2026-12-01T00:00:00Z" (:at meta)) "the original :at stays")
    (is (= merged (:matrix meta)))
    (let [r (first (:reruns meta))]
      (is (= 1 (count (:reruns meta))))
      (is (= "2026-12-02T00:00:00Z" (:at r)))
      (is (= "abc" (:harness-commit r)))
      (is (= false (:dirty r)))
      (is (= "1.7.0" (:agent-version r)))
      (is (= {:cases ["gate"] :versions ["1.13"] :conditions ["noskill"]
              :runs {"gate" 2}}
             (:selector r)))
      (is (= [{:case "gate" :version "1.13" :condition "noskill"}] (:cells r)))
      (is (= {"gate/1.13" "aaa"} (:fixture-hashes r)))))
  (testing "unselected entries keep their stored order"
    (let [stored [(stored-entry "z" "1.0" "noskill" 1 1.0)
                  (stored-entry "a" "1.0" "skill" 1 1.0)]
          merged (runner/merge-matrix
                  stored [(rerun-entry "z" "1.0" "noskill" 1 1.0)])]
      (is (= ["z" "a"] (map :case merged))
          "a sorted merge would move a before z")))
  (testing "a second rerun appends instead of replacing the record"
    (let [meta (runner/rerun-meta {:matrix [] :reruns [{:at "first"}]}
                                  [(rerun-entry "gate" "1.13" "noskill" 1 1.0)]
                                  {:at "second" :harness-commit "def" :dirty true
                                   :agent-version "1.7.0" :hashes {}})]
      (is (= ["first" "second"] (map :at (:reruns meta)))))))

(deftest a-rerun-deletes-only-the-selected-cells
  (let [results (fs/create-temp-dir {:prefix "bench-rerun-write."})
        selected (fs/path results "runs" "gate" "1.13" "noskill" "1")
        other (fs/path results "runs" "gate" "1.13" "skill" "1")
        entries [(rerun-entry "gate" "1.13" "noskill" 1 1.0)]]
    (fs/create-dirs selected)
    (fs/create-dirs other)
    (spit (str (fs/path selected "old.txt")) "old")
    (spit (str (fs/path other "keep.txt")) "keep")
    (runner/rerun! results entries 1
                   (fn [_ {:keys [case version condition run]}]
                     (let [dir (fs/path results "runs" (:name case) version
                                        (:name condition) (str run))]
                       (fs/create-dirs dir)
                       (spit (str (fs/path dir "score.json")) "{}"))))
    (is (not (fs/exists? (fs/path selected "old.txt")))
        "the selected cell is replaced whole")
    (is (= "keep" (slurp (str (fs/path other "keep.txt"))))
        "an unselected cell stays byte-identical")
    (is (fs/exists? (fs/path selected "score.json")))))

(defn- replay-root!
  "A minimal repository root with the real replay adapter and one case."
  []
  (let [root (fs/create-temp-dir {:prefix "bench-rerun-replay."})
        case-dir (fs/path root "bench" "scenarios" "demo" "gate")
        agents (fs/path root "bin" "bench" "agents")
        canned (fs/path root "canned")]
    (fs/create-dirs (fs/path case-dir "fixture" "src"))
    (spit (str (fs/path case-dir "fixture" "src" "a.clj")) "(ns a)\n")
    (fs/create-dirs agents)
    (fs/copy (fs/path (u/agents-dir (u/repo-root)) "replay")
             (fs/path agents "replay") {:copy-attributes true})
    (fs/create-dirs canned)
    (spit (str (fs/path canned "answer.md")) "done")
    (spit (str (fs/path canned "events.jsonl")) "")
    {:root (str root)
     :canned (str canned)
     :case {:dir (str case-dir) :name "gate" :skill "demo"
            :claim "c" :reading "r" :prompt "do it"
            :versions ["1.0"] :runs 1 :temperature 0.0 :timeout 20
            :conditions [{:name "noskill" :skills []}
                         {:name "skill" :skills ["demo"]}]
            :code {} :files []}}))

(deftest a-replay-rerun-replaces-the-cell-and-keeps-the-other-untouched
  (let [{:keys [root canned case]} (replay-root!)
        results (fs/path root "bench" "results")
        selected (fs/path results "runs" "gate" "1.0" "noskill" "1")
        other (fs/path results "runs" "gate" "1.0" "skill" "1")
        entries [{:case case :version "1.0"
                  :condition (first (:conditions case)) :run 1}]
        state (atom {:hashes {}})]
    (fs/create-dirs selected)
    (fs/create-dirs other)
    (spit (str (fs/path selected "old.txt")) "old")
    (spit (str (fs/path other "score.json")) "{\"keep\":true}")
    (runner/rerun!
     results entries 1
     (fn [i entry]
       (runner/execute-run {:root root
                            :case (:case entry)
                            :version (:version entry)
                            :condition (:condition entry)
                            :run (:run entry)
                            :agent "replay" :model "replay"
                            :sampling {}
                            :results-base results
                            :tmp (str (fs/path root "tmp" (str "run-" i)))
                            :state state
                            :extra-env {"BENCH_REPLAY_ENTRY" canned}})))
    (is (not (fs/exists? (fs/path selected "old.txt"))))
    (is (= "completed" (:outcome (u/json-read (fs/path selected "score.json")))))
    (is (= "{\"keep\":true}" (slurp (str (fs/path other "score.json"))))
        "the replay rerun did not touch the other cell")))
