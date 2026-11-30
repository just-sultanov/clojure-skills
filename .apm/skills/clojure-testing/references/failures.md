# Diagnosing a failing test

Reading a failure report, isolating the cause, and fixing flakiness. The
exception triage itself — error phases, `*e`, `ex-data` — is `clojure-repl`
(debugging reference); open it when the test reports `ERROR`.

## Read the report before the code

- **FAIL is a false assertion; ERROR is an uncaught exception.** A FAIL
  compares expected and actual; an ERROR reproduces an exception thrown
  outside `is` — including inside a fixture — and the hunt continues at
  the REPL.
- The report names the test var, the file and line, the enclosing
  `testing` strings, and the `is` message. A report that cannot be read
  is fixed in the test first: add the message, the `testing` string, or a
  structural `match?` assertion
  ([conventions.md](conventions.md)).
- The summary counts what ran: `Ran 3 tests containing 7 assertions.
1 failures, 0 errors.` Trust the counts over your memory of the change;
  `0 tests` means discovery found nothing, not that everything passed.

## Isolate

1. Select the failing test alone — the selection table in `SKILL.md` —
   and confirm it still fails.
2. Copy the failing input out of the report — `:fail` and
   `[:shrunk :smallest]` for a property — and reproduce it at the REPL.
   The session owns the triage; see `clojure-repl`.
3. Shrink the input to the smallest form that still fails, fix the cause,
   and rerun the selection. Do not fix at the prompt and leave the file
   broken.
4. Rerun the whole suite. A test that passes alone but fails in the suite
   shares mutable state with a neighbour; make them independent instead
   of reordering them.

## Flakiness

A test that passes and fails on the same code depends on order, time, or
environment:

- **Order.** kaocha randomizes test order and prints the seed; replay a
  failing order with `--seed <n>`. Make the order irrelevant; do not pin
  it.
- **Time.** Never `Thread/sleep` toward an outcome
  ([clojure-test.md](clojure-test.md) owns the blocking patterns); redef
  the clock and assert the computed values.
- **Randomness.** Give the code a seed or an injected source of random
  values; reproduce with the reported one.
- **Environment.** A temp directory per test, a boundary `with-redefs` for
  HTTP, a stub server for real sockets.

`--plugin kaocha.plugin/print-invocations` ends a kaocha run with the
exact `--focus` command that reruns each failed test — paste it into the
next iteration instead of retyping the selection.

## Big and unreadable output

- A failing `=` on large maps prints both values whole. kaocha renders a
  colored diff of the difference (`--diff-style :none` to disable); on
  plain `clojure.test` output, assert structure with `match?` instead of
  the whole map ([conventions.md](conventions.md)).
- Output printed during a kaocha run is captured and shown only for the
  failing test; read it as part of the failure, and use
  `--no-capture-output` when the timing of the prints matters.
- An `ERROR` with no message: the exception was thrown before any
  assertion ran — often in a fixture or at namespace load. Read the
  exception at the REPL, not the test output.
