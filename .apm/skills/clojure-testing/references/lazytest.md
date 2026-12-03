# lazytest

Writing and running `lazytest` suites: the `defdescribe`/`describe`/`it`
authoring model, context functions, selection, and watch mode. lazytest is
a standalone framework, not a `clojure.test` runner: take it when the
project already uses it, and do not apply `clojure.test` rules inside a
`defdescribe`.

## Ground rules

- **Suites are data.** `defdescribe` returns a suite-building function and
  `describe`/`it` return suites and test cases. The suite body runs when
  the file loads; the test cases run later, when the runner walks the
  tree.
- **No side effects in suite bodies.** Code outside `it` builds the tree.
  Anything that must happen at test time goes inside an `it` or a context
  function.
- **Docstrings are required** for `describe` and `it`; optional for
  `defdescribe`.

## Setup

```clojure
;; deps.edn
:aliases
{:test {:extra-paths ["test"]
        :extra-deps {io.github.noahtheduke/lazytest
                     {:mvn/version "2.1.0"}}
        :main-opts ["-m" "lazytest.main"]}}
```

Clojure 1.10+ and Babashka 1.12.208+; no ClojureScript. lazytest reads
`:lazytest/test` metadata, not `clojure.test`'s `:test`, so the two
frameworks can coexist in one codebase.

## Writing tests

```clojure
(require '[lazytest.core :refer [defdescribe describe it expect]])

(defdescribe +-test "with integers"
  (it "computes the sum of 1 and 2"
    (expect (= 3 (+ 1 2))))
  (describe "commutativity"
    (it "works in both directions"
      (expect (= 3 (+ 2 1))))))
```

- `expect` is an `assert` that reports the form, the value, and the call
  location; an `it` passes when its body throws nothing.
- `expect-it` builds a one-assertion test case:
  `(expect-it "sums" (= 3 (+ 1 2)))`.
- Aliases: `context` for `describe`, `specify` for `it`, `should` for
  `expect`.
- Data computed at load time is evaluated when the suite is built, not
  when the case runs. Literal data is safe; a computed value needs
  `delay`:

```clojure
(defdescribe state-test
  (let [state (delay (my.app/generate-big-state))]
    (expect-it "uses the state" (seq? (force state)))))
```

## Contexts: setup and teardown

- Context macros: `before`, `before-each`, `after`, `after-each`,
  `around`, `around-each`. Call them inside a `describe`, put them in a
  suite's `:context` metadata vector, or register them for the namespace
  with `set-ns-context!`.
- `before` runs in definition order and `after` in reverse. The `around`
  and `-each` variants wrap the cases: `around` once for the suite or
  case it is defined on, `around-each`/`before-each`/`after-each` for
  every nested test case, gathering all parent contexts.
- `around` composes like a `clojure.test` fixture: it receives `f` and
  must call it.
- `with-redefs`, `with-open`, `binding` — anything scoped to a body —
  belong in an `around`. At suite-construction time they have already
  unwound before any `it` runs.

```clojure
(defdescribe db-test
  (let [conn (atom nil)]
    (describe "queries"
      (before (reset! conn (my.db/connect!)))
      (after (my.db/disconnect! @conn))
      (it "returns a row"
        (expect (some? (my.db/fetch-one @conn)))))))
```

## Selection, watch, output

```bash
clojure -M:test                       # everything under test/
clojure -M:test -n my.app-test        # one namespace
clojure -M:test -v my.app-test/x-test # one var
clojure -M:test -i :integration -e :wip
clojure -M:test --watch
```

- Options: `-d`/`--dir`, `-n`/`--namespace`, `-v`/`--var`,
  `-i`/`--include`, `-e`/`--exclude`, `--output`, `--hook`, `--md`,
  `--watch`, `--delay`. `--namespace` and `--var` combine inclusively;
  `--exclude` wins over `--include`.
- A misspelled `-v`/`--var` selects nothing, and the process can still exit 0.
- `{:focus true}` in the metadata map — which every suite and case macro
  takes after the docstring — runs only that test or suite; `{:skip true}`
  removes it, and `:skip` wins. Both flags also exist for a red/green
  loop that does not touch source files.
- Reporters via `--output`: `nested` (default), `dots`, `clojure-test`,
  `quiet`, `debug`; watch mode defaults to `dots`.
- Hooks are the plugin mechanism; the built-in `profiling` and
  `randomize` hooks run by default. `--randomize-seed` replays an order.
- Doc tests: `--md FILE` runs the `clojure` code blocks of a markdown
  file; a form followed by `;; => value` is the assertion, and blocks
  tagged `lazytest/skip=true` are skipped.
- The CLI run ends with `System/exit`: 0 without failures, 1 with any.

## At the REPL

```clojure
(require '[lazytest.repl :as lt])
(lt/run-all-tests)             ; every loaded test namespace
(lt/run-tests 'my.app-test)     ; one namespace or a collection
(lt/run-test-var #'my.app-test/x-test)
```
