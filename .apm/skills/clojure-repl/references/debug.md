# Debugging an exception

Diagnosing an exception at the REPL, making a launcher report visible,
shrinking the failing input, and turning it into a reproduction. Reload
problems are in [reload.md](reload.md); test structure is in `clojure-style`.

## Ground rules

- **Read the phase before the stack.** Clojure classifies errors as
  `:read-source`, `:macro-syntax-check`, `:macroexpansion`,
  `:compile-syntax-check`, `:compilation`, `:execution`,
  `:read-eval-result`, or `:print-eval-result`. A read or compile phase means
  the code did not run; a runtime theory is the wrong start.
- **The exception is data.** `Throwable->map` turns the chain into a map, and
  `ex-data` exposes the map an `ex-info` carries. Read both before changing
  code.
- **Shrink the input.** A failing call with five arguments becomes a failing
  call with one; stop when the form is small enough to paste into `-e`.
- **A fix is a test.** The session proves the diagnosis, not the fix; add the
  failing input to the suite and watch it fail, then pass.
- **Remove instrumentation.** Every `prn`, `tap>`, and temporary `def` added
  during the hunt is deleted before the change is done.

## At the REPL

The REPL catches the exception, prints a triaged message, and binds it to
`*e`:

```clojure
user=> (defn parse [s] (Long/parseLong s))
#'user/parse
user=> (parse "12x")
Execution error (NumberFormatException) at user/parse (REPL:1).
For input string: "12x"
user=> (pst *e)
java.lang.NumberFormatException: For input string: "12x"
    java.lang.Long.parseLong (Long.java:722)
    user/parse (REPL:1)
    ...
user=> (ex-data *e)
nil
```

- `(pst *e)` prints the stack trace of the root cause, 12 frames deep, to
  `*err*`; `(pst *e 40)` widens it.
- `(ex-data *e)` returns the map of an `ExceptionInfo`, `nil` for other
  exceptions.
- `(ex-message *e)`, `(ex-cause *e)`, and `(Throwable->map *e)` give the
  message, the next cause, and the full chain as data.
- `*e` holds the last exception; it is set on failure, not on success.

For an `ex-info`, the data is the first thing to read:

```clojure
user=> (throw (ex-info "order rejected" {:order 42 :reason :closed}))
Execution error (ExceptionInfo) at user/eval1 (REPL:1).
order rejected
user=> (ex-data *e)
{:order 42, :reason :closed}
```

## Where the error came from

When the REPL or launcher triages an exception, it attaches keys under
`:clojure.error/` in `ex-data`:

| Key                     | Meaning                                     |
| ----------------------- | ------------------------------------------- |
| `:clojure.error/phase`  | the phase that failed                       |
| `:clojure.error/source` | file name, without the path                 |
| `:clojure.error/line`   | line number                                 |
| `:clojure.error/column` | column number                               |
| `:clojure.error/symbol` | symbol being expanded, compiled, or invoked |
| `:clojure.error/class`  | cause class                                 |
| `:clojure.error/cause`  | cause message                               |
| `:clojure.error/spec`   | `explain-data` for a spec failure           |

The same pipeline is available to other REPLs and tools:
`Throwable->map`, then `clojure.main/ex-triage`, then
`clojure.main/ex-str`.

## A launcher error

A script, `-m`, or `-e` run has no REPL to keep `*e`. By default
`clojure.main` writes the untriaged report to a temp file and prints the
triaged message; on a CI box the file is easy to miss. Choose the target:

```bash
clojure -M --report stderr -e '(throw (ex-info "boom" {:x 1}))'
clojure -J-Dclojure.main.report=stderr -M -m my.app
clojure -M --report none -m my.app
```

- `--report` is a `clojure.main` init option and must come before `-m`, a
  script path, or `-`. As a JVM property it is
  `-Dclojure.main.report=<target>`.
- The flag wins over the property; `file` is the default and falls back to
  `stderr` when the temp file cannot be written.
- The report target changes where the report goes, not the exit status: an
  uncaught exception still exits 1.
- `none` suppresses the report; use it only when the caller captures the
  exception another way.

## Shrink and reproduce

1. Copy the failing form and its inputs out of the trace or `ex-data`.
2. Run it from the shell, where startup is reproducible:

   ```bash
   clojure -M -e "(require '[my.app.core :as app]) (app/parse \"12x\")"
   ```

3. Replace one input at a time with a literal until the failure is obvious;
   keep the smallest form that still fails.
4. Turn that form into a test with the same input. Test names and fixtures
   are in `clojure-style`; the runner is in `clojure-deps`.
5. Run the test, watch it fail, fix the code, and run it again.

A `:compile-syntax-check` failure has no runtime input to shrink: read the
line and column from `ex-data`, fix the form, and reload. A
`:read-source` failure is a reader problem, often an unbalanced delimiter or
an unknown tag.

## Techniques

- **`prn` at the boundary.** Print the argument on entry and the result on
  exit, then remove the prints.
- **`doto` for one value.** `(doto x prn)` prints without restructuring the
  expression.
- **Inline `def` for a local.** `(def debug-x x)` inside a function makes a
  local inspectable at the prompt; delete it with the fix.
- **`tap>` for deep values.** It does not change the return value; add the
  tap first and remove it after.
- **`clojure.repl/root-cause`.** Peels wrapper exceptions when the top of the
  chain is a framework wrapper.
- **A stale error.** Reload or restart before believing an exception that
  names a form you already changed; see [reload.md](reload.md).

## Rules

- **Do not read only the top frame.** `pst` already drops
  `clojure.lang.RestFn` and `clojure.lang.AFn`; the first frame in your
  namespace is the one to inspect.
- **Use `ex-data`, not string parsing.** A message is for humans; the data is
  for the program and for the test fixture.
- **Capture the input.** A reproduction with a re-typed input is a different
  bug; bind the exact value first.
- **Do not silence the report.** `--report none` before the cause is known
  hides the only evidence.
- **Do not fix at the prompt.** A corrected definition that exists only in
  the session leaves the file broken; edit, reload, and test.
- **Write the regression test.** The exception is fixed when the test that
  failed now passes and no neighboring test changed.
