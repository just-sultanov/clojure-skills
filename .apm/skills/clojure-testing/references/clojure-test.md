# clojure.test mechanics

Fixtures, running tests from the REPL, asynchronous bodies, JUnit output,
and the exit code a bespoke runner must set. Test shape and assertions are
in [conventions.md](conventions.md); third-party runners are in
[runners.md](runners.md).

## Ground rules

- **`:once` wraps the namespace, `:each` wraps every `deftest`.** Pick the
  scope that matches the cost of the setup, not the habit.
- **A fixture calls `f` exactly once** and cleans up after `f` returns, in
  `finally` when it must run even on failure.
- **Async blocks, it does not return early.** A `deftest` is finished when
  its body returns; the body must not finish before the answer exists.

## Fixtures

```clojure
(use-fixtures :each
  (fn [f]
    (with-redefs [my.clock/now (constantly (java.time.Instant/parse "2026-01-01T00:00:00Z"))]
      (f))))
```

- A fixture is a function of `f` that sets up, calls `(f)`, and tears
  down. An exception before `(f)` skips the test silently; a missing `(f)`
  runs nothing.
- A temp directory, a connection, or any per-run resource belongs in a
  fixture, not in a top-level mutable `def` in the test namespace.
- Reuse a combination across namespaces with `join-fixtures`:

```clojure
(def common
  (clojure.test/join-fixtures [db-fixture clock-fixture]))

(use-fixtures :once common)
```

- `run-test`/`run-test-var` apply both scopes to the single var; a bare
  `test-var` applies no fixture at all.

## Running tests

```clojure
(require 'my.app-test)
(clojure.test/run-test 'my.app-test/parse-test) ; one var, with fixtures (1.11+)
(clojure.test/run-tests 'my.app-test)           ; the namespace
(clojure.test/test-var #'my.app-test/parse-test) ; the body only, no fixtures
(clojure.test/run-all-tests #".*core.*")       ; loaded namespaces matching a regex
```

- `run-test` and `run-test-var` need Clojure 1.11
  (`clojure-versions`); they print the summary of the single var.
- `test-var` runs the var body and reports an uncaught exception as
  `:error`; it is the fast loop while the fixtures are irrelevant.
- `run-all-tests` tests only namespaces that are already loaded; require
  first — it is not a discovery mechanism.
- Every call returns and prints a summary map with `:test`, `:pass`,
  `:fail`, and `:error` counts; `successful?` is the predicate.

## A bespoke runner

With no third-party runner, a `-main` that runs the suite and fails the
process:

```clojure
(ns test-runner
  (:require [clojure.test :as t]
            [my.app-test]))

(defn -main [& _]
  (System/exit (if (t/successful? (t/run-tests 'my.app-test)) 0 1)))
```

- Require every test namespace first; `run-tests` takes namespace symbols
  and sets no exit code.
- Under Babashka this is the `test-runner.clj` pattern wired into a
  `bb test` task — see `clojure-babashka`.

## Asynchronous code

`clojure.test` has no async test support: the runner waits for the body to
return. Block until the answer exists, and always with a timeout:

```clojure
(deftest job-callback-test
  (let [result (promise)]
    (start-job! {:on-complete (partial deliver result)})
    (let [v (deref result 1000 ::timeout)]
      (is (not= ::timeout v) "the job completed within 1s")
      (is (valid-job? v)))))
```

- A bare `deref` hangs the suite forever when the callback never fires;
  the timeout turns that into a readable failure. Assert the timeout
  sentinel first.
- For a `future`, `deref` it with a timeout; for `core.async`, use
  `alt!!` against the channel and `(timeout <ms>)`.
- Runners change none of this: kaocha and the cognitect runner wait for
  the body to return, so the body must block.
- One `Thread/sleep` before the assertion is hope, not synchronization.
  Poll for the condition instead, with a bound:

```clojure
(let [deadline (+ (System/nanoTime) (* 5 1e9))]
  (loop []
    (cond
      (ready?) nil
      (< (System/nanoTime) deadline) (do (Thread/sleep 20) (recur))
      :else (is false "never became ready"))))
```

## Reports

- The default reporter prints `FAIL in (x-test) (file:line)` for a false
  assertion and `ERROR in (x-test)` for an uncaught exception, then a
  summary line such as `Ran 3 tests containing 7 assertions.`
- `clojure.test.junit/with-junit-output` produces JUnit XML for a CI that
  ingests reports:

```clojure
(require '[clojure.test.junit :as junit])
(junit/with-junit-output
  (clojure.test/run-tests 'my.app-test))
```

- Reading a failure and hunting its cause is
  [failures.md](failures.md).
