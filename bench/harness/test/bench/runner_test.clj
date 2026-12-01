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
    (is (true? (runner/replaceable-results? default default)) "bench/results may hold combined.md alone")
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
