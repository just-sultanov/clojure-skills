# Testing

Running the built-in `clojure.test` under Babashka: a test task that fails
the process, the built-in test.check gates, and the JUnit report. The
general rules — test shape, assertions, fixtures, and property testing —
are in `clojure-testing`; the task runner is in [tasks.md](tasks.md).

## Ground rules

- **`clojure.test` is built in.** Do not add a test library to run ordinary
  unit tests; add one only for a runner feature the project needs.
- **A test task must fail the process.** `run-tests` returns a summary and
  does not set the exit code; call `System/exit` on `fail` or `error`.

## Layout

```text
src/my/app.clj
test/my/app_test.clj
test_runner.clj
bb.edn
```

- A namespace `my.app-test` lives at `test/my/app_test.clj`; hyphens become
  underscores in the file name. Test shape and naming rules are in
  `clojure-testing`.
- Put `"src"` and `"test"` in `bb.edn` `:paths`, and the test runner on a
  path the task can require.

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
  `run-all-tests` runs only namespaces that are already loaded; use it
  with a regex after an explicit require, not as a discovery mechanism.
- Exit `1` on `fail` or `error`; exit `0` otherwise. CI reads only the
  code.

```bash
bb test
echo $?
```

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

Generator choice, shrinking, and reading a failure are in `clojure-testing`.

## CI and reporting

- The test task is the CI entry point: pin the Babashka version, run `bb test`,
  and let the exit code fail the job.
- `clojure.test.junit` writes JUnit XML when the CI system needs a report;
  wrap the namespace or the run in `with-junit-output`.
- A JVM-only test suite is `clojure -M:test` through a `clojure` task; the
  alias and classpath belong to `clojure-deps`, the runner choice to
  `clojure-testing`.
