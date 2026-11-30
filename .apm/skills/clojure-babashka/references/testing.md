# Testing

Running the built-in `clojure.test` under Babashka: layout, a test task,
fixtures, assertions, property checks, and the exit code CI reads. The task
runner is in [tasks.md](tasks.md); the JVM test workflow is in `clojure-deps`.

## Ground rules

- **`clojure.test` is built in.** Do not add a test library to run ordinary
  unit tests; add one only for a runner feature the project needs.
- **A test task must fail the process.** `run-tests` returns a summary and does
  not set the exit code; call `System/exit` on `fail` or `error`.
- **Tests are independent.** No shared mutable state, no order dependency, and
  no `Thread/sleep` as a synchronization device.
- **Mock at the boundary.** `with-redefs` around a clock, an HTTP call, or an
  environment lookup; pass a function when the dependency is yours.
- **A property test is a test.** Keep it deterministic and shrinking; do not
  use it as a substitute for a named example.

## Layout

```text
src/my/app.clj
test/my/app_test.clj
test_runner.clj
bb.edn
```

- A namespace `my.app-test` lives at `test/my/app_test.clj`; hyphens become
  underscores in the file name.
- Put `"src"` and `"test"` in `bb.edn` `:paths`, and the test runner on a path
  the task can require.
- A test namespace requires the code under test with an alias, just like a
  source namespace.

## A test task

```clojure
;; test_runner.clj
(ns test-runner
  (:require [clojure.test :as t]
            [my.app-test]
            [my.other-test]))

(defn -main [& _]
  (let [{:keys [fail error]} (t/run-tests 'my.app-test 'my.other-test)]
    (System/exit (if (pos? (+ fail error)) 1 0))))
```

```clojure
{:paths ["src" "test" "."]
 :tasks
 {test {:doc "Run the test suite"
        :task ((requiring-resolve 'test-runner/-main))}}}
```

- `requiring-resolve` loads the runner before calling it; a bare
  `(test-runner/-main)` is analyzed before the namespace exists and fails.
- `run-tests` takes namespace symbols; require every test namespace first.
- `run-all-tests` runs only namespaces that are already loaded; use it with a
  regex after an explicit require, not as a discovery mechanism.
- Exit `1` on `fail` or `error`; exit `0` otherwise. CI reads only the code.

```bash
bb test
echo $?
```

## Assertions

```clojure
(ns my.app-test
  (:require [clojure.test :refer [deftest is are testing]]
            [my.app :as app]))

(deftest parse-port-test
  (testing "accepts a number"
    (is (= 8080 (app/parse-port "8080"))))
  (testing "rejects a word"
    (is (thrown-with-msg? clojure.lang.ExceptionInfo
                          #"not a port"
                          (app/parse-port "http")))))

(deftest even?-test
  (are [n expected] (= expected (app/even? n))
    2 true
    3 false
    0 true))
```

- `testing` names a scenario in the failure output; one `deftest` per logical
  behavior.
- `are` expands to one assertion per row; use it for a table of inputs.
- `thrown?` checks the class, `thrown-with-msg?` the class and message regex.
  Assert the `ex-data` when the caller branches on it.
- `is` with a message is for a failure a reader cannot infer from the form:
  `(is (= 200 status) "expected a successful response")`.

## Fixtures

```clojure
(use-fixtures :each
  (fn [f]
    (with-redefs [my.clock/now (constantly (java.time.Instant/parse "2026-01-01T00:00:00Z"))]
      (f))))
```

- `:once` wraps the whole namespace; `:each` wraps every `deftest`.
- A fixture must call `f` exactly once and clean up in `finally`.
- A temp directory is a fixture, not a global constant:
  `fs/with-temp-dir` inside the test or fixture keeps runs isolated.
- Do not redef a var you also test; mock the boundary the code calls.

## Property checks

`clojure.test.check` is built in when `bb describe` reports
`:feature/test-check true`. The built-in namespaces are
`clojure.test.check`, `clojure.test.check.generators`, and
`clojure.test.check.properties`; `clojure.test.check.clojure-test` is not
built in, so use `quick-check` inside a `deftest`:

```clojure
(ns my.prop-test
  (:require [clojure.test :refer [deftest is]]
            [clojure.test.check :as tc]
            [clojure.test.check.generators :as gen]
            [clojure.test.check.properties :as prop]))

(deftest reverse-twice-test
  (is (:pass? (tc/quick-check 100
                (prop/for-all [v (gen/vector gen/int)]
                  (= v (reverse (reverse v))))))))
```

- `quick-check` returns a map; `:pass?` is the assertion, and `:shrunk` carries
  the smallest failing case.
- Keep the iteration count in the test; a random default makes a slow test
  harder to reproduce.
- A failing property should report the generator input, not just `false`.

## CI and reporting

- The test task is the CI entry point: pin the Babashka version, run `bb test`,
  and let the exit code fail the job.
- `clojure.test.junit` writes JUnit XML when the CI system needs a report;
  wrap the namespace or the run in `with-junit-output`.
- A JVM-only test suite is `clojure -M:test` through a `clojure` task; the
  alias and classpath belong to `clojure-deps`, not to `bb.edn`.
