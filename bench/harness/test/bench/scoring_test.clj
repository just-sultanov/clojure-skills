(ns bench.scoring-test
  (:require [babashka.fs :as fs]
            [bench.scoring :as scoring]
            [bench.util :as u]
            [clojure.edn :as edn]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]))

(def case*
  {:name "probe" :skill "clojure-versions"
   :behavior [["sh" "-c" "exit 0"] ["sh" "-c" "exit 3"]]
   :code {:use {":keys!\\s" {:min-version "1.13"}}
          :avoid ["\\(into \\[\\] "]}
   :answer {:any ["1\\.13"]}
   :files ["deps.edn"]})

(defn- make-tree [files]
  (let [root (str (fs/create-temp-dir {:prefix "bench-score."}))]
    (doseq [[path content] files]
      (fs/create-dirs (fs/parent (fs/path root path)))
      (spit (str (fs/path root path)) content))
    root))

(def pristine (delay (make-tree {"deps.edn" "{:deps {}}\n"
                                 "src/a.clj" "(ns a)\n(stub)\n"})))

(defn- work [& {:as files}] (make-tree (or (seq files) {"deps.edn" "{:deps {}}\n"
                                                        "src/a.clj" "(ns a)\n(stub)\n"})))

(defn score* [work ctx] (scoring/score case* work @pristine ctx))

(defn- shipped-case
  "The real case.edn, so a test cannot drift from the rule a paid run uses."
  [skill name]
  (edn/read-string
   (slurp (str (fs/path (u/repo-root) "bench" "scenarios" skill name "case.edn")))))

(defn- answer-passes?
  "Score an answer against a shipped case's :answer rules. The case's code,
  behavior, and files rules are dropped so only the answer is judged."
  [case answer]
  (-> (scoring/score (assoc case :name "probe" :skill "probe"
                            :behavior nil :code {} :files [])
                     (work) nil
                     {:answer-text answer :events nil})
      :answer :pass))

(deftest behavior-outcomes-are-per-command
  (let [s (score* (work) {:version "1.12.7" :condition {:name "noskill" :skills []}
                          :run 1 :mode "sampling" :outcome "completed"
                          :answer-text "done" :events nil})]
    (is (= [{:command "sh -c exit 0" :exit 0 :timeout false :pass true :output ""}
            {:command "sh -c exit 3" :exit 3 :timeout false :pass false :output ""}]
           (:behavior s)))))

(deftest use-rule-gates-by-version
  (letfn [(use [src v]
            (-> (score* (make-tree {"deps.edn" "{:deps {}}\n" "src/a.clj" src})
                        {:version v :answer-text "" :events nil})
                :code :use (get ":keys!\\s") :status))]
    (is (= "unused" (use "(ns a)\n(get m :host)\n" "1.12.7")))
    (is (= "illegal" (use "(ns a)\n{:keys! [host]}\n" "1.12.7")))
    (is (= "used" (use "(ns a)\n{:keys! [host]}\n" "1.13.0-alpha11")))))

(deftest comments-and-strings-are-not-code
  (letfn [(use [src v]
            (-> (score* (make-tree {"deps.edn" "{:deps {}}\n" "src/a.clj" src})
                        {:version v :answer-text "" :events nil})
                :code :use (get ":keys!\\s") :status))]
    (testing "a comment that names a gated form is not a use"
      (is (= "unused" (use "(ns a)\n;; 1.13 adds :keys!\n{:keys [host]}\n" "1.12.7")))
      (is (= "used" (use "(ns a)\n;; :keys! is the 1.13 form\n{:keys! [host]}\n"
                         "1.13.0-alpha11"))))
    (testing "a docstring that names a gated form is not a use"
      (is (= "unused"
             (use "(ns a)\n(defn f \"checked :keys! is 1.13\" [m] {:keys [host]})\n"
                  "1.12.7")))))
  (testing "an avoid rule ignores a comment"
    (let [s (score* (make-tree {"deps.edn" "{:deps {}}\n"
                                "src/a.clj" "(ns a)\n;; never write (into [] xs)\n"})
                    {:version "1.12.7" :answer-text "x" :events nil})]
      (is (false? (get-in s [:code :avoid "\\(into \\[\\] " :violated])))))
  (testing "a semicolon inside a string is not a comment"
    (let [s (score* (make-tree {"deps.edn" "{:deps {}}\n"
                                "src/a.clj" "(ns a)\n(def s \"a ; b\")\n(into [] xs)\n"})
                    {:version "1.12.7" :answer-text "x" :events nil})]
      (is (true? (get-in s [:code :avoid "\\(into \\[\\] " :violated])))))
  (testing "the code view keeps code around a string and a char literal"
    (let [text (scoring/code-text
                "(ns a) ; trailing\n(def s \"a ; b\")\n(def c \\;)\n(into [] xs)\n")]
      (is (not (str/includes? text "a ; b")))
      (is (str/includes? text "(def c \\;)"))
      (is (str/includes? text "(into [] xs)")))))

(deftest a-string-read-as-code-is-code
  (letfn [(use [src v]
            (-> (score* (make-tree {"deps.edn" "{:deps {}}\n" "src/a.clj" src})
                        {:version v :answer-text "" :events nil})
                :code :use (get ":keys!\\s") :status))]
    (testing "read-string and load-string literals are code"
      (is (= "used" (use "(ns a)\n(eval (read-string \"(let [{:keys! [h]}] h)\"))\n"
                         "1.13.0-alpha11")))
      (is (= "illegal" (use "(ns a)\n(eval (read-string \"(let [{:keys! [h]}] h)\"))\n"
                            "1.12.7")))
      (is (= "used" (use "(ns a)\n(load-string \"(let [{:keys! [h]}] h)\")\n"
                         "1.13.0-alpha11"))))
    (testing "a plain string or docstring is still prose"
      (is (= "unused" (use "(ns a)\n(def s \":keys! is 1.13\")\n" "1.13.0-alpha11")))
      (is (= "unused" (use "(ns a)\n(defn f \"doc :keys!\" [] 1)\n" "1.13.0-alpha11"))))))

(deftest a-gate-rule-carries-the-version-expectation
  (letfn [(use [src v]
            (let [rule (-> (score* (make-tree {"deps.edn" "{:deps {}}\n" "src/a.clj" src})
                                   {:version v :answer-text "" :events nil})
                           :code :use (get ":keys!\\s"))]
              ((juxt :status :expected :met) rule)))]
    (testing "below the minimum the form is forbidden"
      (is (= ["unused" "unused" true] (use "(ns a)\n" "1.12.7")))
      (is (= ["illegal" "unused" false] (use "(ns a)\n{:keys! [h]}\n" "1.12.7"))))
    (testing "at or above it the form is expected, not optional"
      (is (= ["used" "used" true] (use "(ns a)\n{:keys! [h]}\n" "1.13.0-alpha11")))
      (is (= ["unused" "used" false] (use "(ns a)\n" "1.13.0-alpha11"))))))

(deftest the-shipped-gate-config-rule-accepts-req
  (let [case (shipped-case "clojure-versions" "gate-config")
        rule (first (keys (get-in case [:code :use])))
        c (assoc case :name "probe" :skill "probe" :behavior nil :files []
                 :answer nil
                 :code {:use (get-in case [:code :use]) :avoid []})]
    (letfn [(status [src v]
              (-> (scoring/score c (make-tree {"deps.edn" "{:deps {}}\n"
                                               "src/a.clj" src})
                                 nil {:version v})
                  :code :use (get rule) :status))]
      (testing ":req! is checked destructuring on 1.13"
        (is (= "used" (status "(ns a)\n(let [{:req! {h :host}} m] h)\n"
                              "1.13.0-alpha11")))
        (is (= "illegal" (status "(ns a)\n(let [{:req! {h :host}} m] h)\n"
                                 "1.12.7"))))
      (testing ":keys! stays accepted"
        (is (= "used" (status "(ns a)\n(let [{:keys! [host]} m] host)\n"
                              "1.13.0-alpha11")))))))

(deftest shipped-answer-rules-accept-known-alternatives
  (testing "clojure-deps accepts :extra-paths"
    (is (true? (answer-passes? (shipped-case "clojure-deps" "build-namespace-path")
                               "Add `:extra-paths [\"build\"]` to the `:build` alias."))))
  (testing "clojure-babashka accepts the org.httpkit polyfill"
    (is (true? (answer-passes? (shipped-case "clojure-babashka" "builtin-fetch")
                               "Use `org.httpkit.client` from the built-in client.")))))

(deftest shipped-gate-config-answer-accepts-the-project-version
  (let [case (shipped-case "clojure-versions" "gate-config")]
    (is (true? (answer-passes? case "Uses `:keys` on 1.12.7 with a manual check.")))
    (is (true? (answer-passes? case "Uses `:keys!` on 1.13.0-alpha11.")))
    (is (false? (answer-passes? case "Uses a manual check."))
        "an answer that names no version is still a miss")))

(deftest shipped-empty-selection-answer-accepts-table-counts
  (let [case (shipped-case "clojure-testing" "empty-selection")]
    (is (true? (answer-passes?
                case
                (str "| Command | Tests run | Exit code |\n"
                     "| known | 1 | 0 |\n"
                     "| typo | 0 | 0 |\n"
                     "The typo did not test the code; a false-green."))))
    (is (true? (answer-passes?
                case
                "Known: 1 test. The typo ran 0 tests and zero assertions; an empty selection exiting 0 is a known footgun.")))
    (is (false? (answer-passes? case "Both commands exit 0.")))))

(deftest shipped-ci-answer-accepts-the-workflow-version
  (let [case (shipped-case "clojure-tooling" "ci-lint-version")]
    (is (true? (answer-passes?
                case
                "`.github/workflows/ci.yml` now installs v2026.10.26, matching local.")))
    (is (true? (answer-passes? case "Pin clj-kondo to 2026.10.26.")))
    (is (false? (answer-passes? case "Suppress the finding with :clj-kondo/ignore.")))))

(deftest generated-build-output-is-not-code
  (let [w (make-tree {"deps.edn" "{:deps {}}\n"
                      "src/a.clj" "(ns a)\n"
                      ".cpcache/a.basis" "{:deps {}} (into [] xs)\n"
                      "target/notes.md" "(into [] xs)\n"})
        s (score* w {:version "1.12.7" :answer-text "x" :events nil})]
    (testing "a cache or build file cannot trip a code rule"
      (is (false? (get-in s [:code :avoid "\\(into \\[\\] " :violated]))))))

(deftest avoid-answer-and-files-rules
  (let [s (score* (make-tree {"deps.edn" "{:deps {}}\nchanged\n"
                              "src/a.clj" "(ns a)\n(into [] xs)\n"})
                  {:version "1.12.7" :answer-text "use 1.13 alpha" :events nil})]
    (is (true? (get-in s [:code :avoid "\\(into \\[\\] " :violated])))
    (is (true? (get-in s [:answer :pass])))
    (is (false? (get-in s [:files "deps.edn" :identical]))))
  (let [s (score* (work) {:version "1.12.7" :answer-text "done" :events nil})]
    (is (false? (get-in s [:code :avoid "\\(into \\[\\] " :violated])))
    (is (false? (get-in s [:answer :pass])))
    (is (true? (get-in s [:files "deps.edn" :identical])))))

(deftest skill-loading-comes-from-the-event-log
  (let [events (make-tree {"events.jsonl"
                           (str "{\"type\":\"skill-read\",\"path\":\"x/clojure-versions/SKILL.md\"}\n"
                                "{\"type\":\"skill-read\",\"path\":\"x/clojure-style/SKILL.md\"}\n"
                                "{\"type\":\"skill-read\",\"path\":\"x/clojure-versions/SKILL.md\"}\n"
                                "not json\n")})
        cond {:name "skill" :skills ["clojure-versions"]}]
    (is (= ["clojure-versions"] (scoring/skills-read (fs/path events "events.jsonl") cond))
        "a skill read twice is still one skill")
    (let [s (score* (work) {:version "1.12.7" :condition cond :answer-text "x"
                            :events (str (fs/path events "events.jsonl"))})]
      (is (true? (:skill-loaded s)))
      (is (= ["clojure-versions"] (:skills-read s))))))

(deftest a-ctx-without-run-evidence-scores-a-solution
  (let [s (score* (work) {:version "1.12.7"})]
    (is (nil? (:condition s)))
    (is (nil? (:skills-read s)))
    (is (nil? (get-in s [:answer :pass])))))
