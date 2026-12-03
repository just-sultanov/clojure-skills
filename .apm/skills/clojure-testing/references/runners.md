# Test runners

Choosing and configuring a runner for `clojure.test` tests: the cognitect
test-runner and kaocha. lazytest is a different authoring model, in
[lazytest.md](lazytest.md); the alias mechanics and exec modes are
`clojure-deps`; running from the REPL without a runner is
[clojure-test.md](clojure-test.md).

## Ground rules

- **One runner per project.** Two runners read the same directory but
  disagree on discovery, filtering, and reporting; pick one and wire CI to
  it.
- **The alias stays minimal.** `:extra-paths ["test"]`, the runner
  dependency, and one entry point. Runner configuration belongs to the
  runner's own file — `tests.edn` for kaocha — not to growing `:main-opts`.
- **The command must fail the process.** Both runners exit non-zero on
  failure; keep that when you change the invocation or add flags.

## cognitect test-runner

The standard discovery runner for `deps.edn` projects:

```clojure
;; deps.edn
:aliases
{:test {:extra-paths ["test"]
        :extra-deps {io.github.cognitect-labs/test-runner
                     {:git/tag "v0.5.1" :git/sha "dfb30dd"}}
        :main-opts ["-m" "cognitect.test-runner"]}}
```

`-M` style:

```bash
clj -M:test                       # everything under test/
clj -M:test -n my.app-test        # one namespace
clj -M:test -v my.app-test/x-test # one var
clj -M:test -i :integration       # only tests tagged ^:integration
clj -M:test -e :slow              # everything except :slow
```

`-X` style, with `:exec-fn cognitect.test-runner.api/test`:

```bash
clj -X:test :vars '[my.app-test/x-test]'
clj -X:test :nses '[my.app-test]'
clj -X:test :dirs '["test" "integration"]'
clj -X:test :includes '[:integration]'
```

- Discovery defaults to the `test` directory and namespaces matching
  `.*-test$`; override with `-d`, `-n`, `-r`, or `:dirs`, `:nses`,
  `:patterns`.
- `-i`/`:include` and `-e`/`:exclude` read test var metadata;
  exclusions take priority over inclusions.
- A misspelled `-v`/`:vars` selects nothing: the runner prints
  `Ran 0 tests` and still exits 0.
- Collections passed to `-X` need edn quoting — `'[my.app-test]'`, not
  `[my.app-test]` (`clojure-deps` owns the quoting rules).
- Choose it when discovery and selection are all the project needs; it has
  no watch mode, no config file, and plain `clojure.test` output.

## kaocha

A full-featured runner over `clojure.test` tests:

```clojure
:aliases
{:test {:extra-deps {lambdaisland/kaocha {:mvn/version "1.91.1392"}}
        :main-opts ["-m" "kaocha.runner"]}}
```

```bash
clojure -M:test                          # all suites
clojure -M:test --focus my.app-test/x-test
clojure -M:test --watch                  # rerun on file change
clojure -M:test --fail-fast
clojure -M:test --test-help
```

Configuration lives in `tests.edn`:

```clojure
#kaocha/v1
{:tests [{:id :unit
          :test-paths ["test"]}]
 :plugins [:kaocha.plugin/profiling]}
```

- `#kaocha/v1 {}` alone is a valid start: it defaults to `src/` and
  `test/`, namespaces ending in `-test`, and a `:unit` suite.
  `--print-config` prints the merged result — read it before debugging
  discovery.
- Suites are first-class: several `{:id ... :test-paths ...}` entries, and
  `clojure -M:test unit` runs one suite.
- Selection flags: `--focus` and `--skip` take a suite id, a namespace, or
  a var; `--focus-meta` and `--skip-meta` take metadata keywords.
  `--focus-meta` is ignored when no test carries the tag, so a typo runs
  everything — verify the count in the output.
- `--focus` with a misspelled var selects nothing: kaocha prints
  `WARNING: All N tests were skipped` and still exits 0.
- Order is randomized by default and the seed is printed; replay with
  `--seed <n>`, pin order with `--no-randomize`.
- Output is captured by default and only shown for failing tests;
  `--no-capture-output` shows it live. `--no-color` drops ANSI codes for
  CI logs.
- kaocha detects a test that ran without assertions and a single-argument
  `=`, and renders colored diffs of expected vs actual; turn the diff off
  with `--diff-style :none`.
- Plugins: `profiling` (slowest tests), `print-invocations` (paste-ready
  `--focus` lines after each failure), `notifier`, `version-filter`,
  `hooks`, `preloads`. JUnit XML comes from the separate
  `lambdaisland/kaocha-junit-xml` dependency.
- kaocha requires Clojure 1.9+ and also runs under Babashka
  (`bb -m kaocha.runner/-main`).

### At the REPL

```clojure
(require '[kaocha.repl :as k])
(k/run :unit)                              ; a suite
(k/run 'my.app-test)                       ; a namespace
(k/run 'my.app-test/x-test)                ; one or more vars
(k/run {:config-file "tests_ci.edn"})      ; a map is extra config
(kaocha.watch/run (kaocha.repl/config))    ; watch mode in the session
```

- `(k/run)` with no arguments runs the current namespace `*ns*`;
  `k/run-all` runs every suite.
- A trailing map is merged over `tests.edn`; `:config-file` relocates the
  configuration.
- `(kaocha.repl/run (deftest ...))` redefines and runs the test in one
  form.
