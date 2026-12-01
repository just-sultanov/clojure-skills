(ns bench.checker-test
  (:require [babashka.fs :as fs]
            [bench.checker :as checker]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]))

(def sample
  "## Coverage

| Skill | Scenario | Verified by |
| --- | --- | --- |
| `clojure-versions` | `gate-config`, `review-trap` | behavior, code |
| `clojure-editing` | none: the `form` CLI is tested directly | `clojure-editing:test` |
| `clojure-repl` | none: needs a live REPL | - |

## Next

Other text.")

(deftest coverage-rows-parse-with-the-column-shape
  (let [rows (checker/parse-coverage-rows sample)]
    (is (= 3 (count rows)))
    (is (= {:skill "clojure-versions"
            :scenario "gate-config, review-trap"
            :verified "behavior, code"}
           (first rows)))
    (is (= "none: the form CLI is tested directly" (:scenario (second rows))))
    (is (= "-" (:verified (last rows))))))

(deftest no-table-yields-no-rows
  (is (empty? (checker/parse-coverage-rows "# Other\n\nnothing here")))
  (is (empty? (checker/parse-coverage-rows "## Coverage\n\n| Skill | Scenario | Verified by |\n| --- | --- | --- |\n"))))

(defn- make-coverage-root
  "A root with two skills and one scenario for the defers-nothing check."
  [coverage]
  (let [root (str (fs/create-temp-dir {:prefix "bench-coverage."}))]
    (fs/create-dirs (fs/path root ".apm" "skills" "s"))
    (fs/create-dirs (fs/path root ".apm" "skills" "t"))
    (fs/create-dirs (fs/path root "bench" "scenarios" "s" "probe"))
    (fs/create-dirs (fs/path root "bench" "scenarios" "t" "probe2"))
    (spit (str (fs/path root "bench" "readme.md"))
          (str "## Coverage\n\n" coverage))
    root))

(deftest a-deferral-cannot-hide-an-existing-scenario
  (let [root (make-coverage-root
              (str "| Skill | Scenario | Verified by |\n"
                   "| --- | --- | --- |\n"
                   "| `s` | none: deferred for now | - |\n"
                   "| `t` | `probe2` | behavior |\n"))
        errors (atom [])]
    (checker/check-coverage root errors)
    (is (some #(str/includes? % "s defers but has scenario probe") @errors))
    (is (not-any? #(str/includes? % "t defers") @errors))))

(deftest a-missing-expected-use-form-is-a-stub-difference
  (is (true? (checker/stub-differs?
              {:code {:use {":keys!\\s" {:status "unused" :met false}} :avoid {}}})))
  (is (true? (checker/stub-differs?
              {:code {:use {":keys!\\s" {:status "illegal" :met false}} :avoid {}}})))
  (is (false? (checker/stub-differs?
               {:code {:use {":keys!\\s" {:status "unused" :met true}} :avoid {}}})))
  (is (true? (checker/stub-differs? {:behavior [{:pass false}]}))))
