# Inspecting state

Looking up documentation and source, listing namespace contents, reading the
REPL result vars, and carrying values out of deep code with `tap>`.
Reloading is in [reload.md](reload.md).

## Ground rules

- **Look it up in the session.** `doc`, `source`, and `dir` read what is
  loaded; a docstring from memory is a guess.
- **Require before asking.** Documentation and search cover loaded
  namespaces and special forms only. `(doc clojure.set/union)` prints nothing
  until `clojure.set` is required.
- **Read the value, not the type.** Print with `prn` or `pp`, not `str`; an
  object that prints as `#object[...]` hides the data you need.
- **Taps are global and effectful.** `tap>` discards without a registered
  tap, and a registered tap runs for every value the program sends. Add one
  for the investigation and remove it.

## Documentation and source

```clojure
(doc clojure.string/join)   ; docstring, arglists, and spec
(source clojure.string/join) ; the form that defined the var
(dir clojure.string)        ; public vars, one per line
(apropos "join")            ; vars whose names match
(find-doc "join")           ; vars whose docstring or name matches
(doc clojure.string)        ; namespace docstring
```

- `doc` accepts a var, a special form, a namespace, or a spec keyword.
- `source` needs the defining `.clj` or `.cljc` on the classpath. It prints
  `Source not found` for Java methods, AOT-only classes, and vars defined at
  the prompt.
- `dir` accepts a namespace or an alias defined in the current namespace:
  `(dir str)` works after `(require '[clojure.string :as str])`.
- `apropos` matches names; `find-doc` searches docstrings and names, so it
  finds a var whose name you have forgotten.

## Namespace contents

```clojure
(ns-publics 'my.app.core)   ; name -> var, public only
(ns-interns 'my.app.core)   ; name -> var, including private
(ns-aliases *ns*)           ; alias -> namespace
(ns-map *ns*)               ; every name visible here
(resolve 'my.app.core/handle)  ; var or nil
(var-get #'my.app.core/handle) ; the current value
(loaded-libs)               ; every lib required in this JVM
```

`ns-publics` and `ns-interns` work on a namespace object or a symbol. Use
them to find the name you need, then `doc` or `source` on it. `loaded-libs`
is the set that `require` consults, so it tells you whether a file was
actually loaded.

## REPL result vars

The REPL binds the last three results and the last exception:

```clojure
user=> (+ 1 2)
3
user=> *1
3
user=> (throw (ex-info "boom" {:x 1}))
Execution error (ExceptionInfo) at user/eval1 (REPL:1).
boom
user=> *e
#error {
 :cause "boom"
 ...
}
```

- `*1`, `*2`, and `*3` hold the last three results; `*e` holds the last
  exception.
- They are REPL bindings, not ordinary globals: a script or `clojure -e` run
  does not set them.
- `*e` is more useful through `pst`, `ex-data`, and `Throwable->map` than as
  a printed object; see [debug.md](debug.md).

## Printing

```clojure
(prn {:a 1})          ; readable, one line
(pp {:a 1})           ; pretty, referred in the user namespace
(pprint {:a 1})       ; the same function, qualified
```

`pp` and `pprint` are referred in the `user` namespace along with `doc`,
`source`, `dir`, `apropos`, `pst`, and `javadoc`. Switch namespace and they
are gone unless the new `ns` refers them.

`clojure.inspector/inspect` opens a Swing window for a nested structure; it
needs a display and is not available in a headless container.

## Taps

`tap>` sends a value to every registered tap, which is a better debug `prn`
when the value appears deep in a call chain:

```clojure
(add-tap #(prn ::tap %))
(tap> {:op :ping :t 12})
;; prints ::tap {:op :ping, :t 12}
(remove-tap the-same-fn)   ; keep the fn in a var to remove it
```

- With no taps registered, `tap>` discards the value silently.
- A tap may block briefly; a blocking tap drops values rather than impeding
  the program.
- Taps receive every value the program sends, so remove an investigation tap
  before leaving.

## Rules

- **Require first.** Docs, source, and search see loaded namespaces only;
  `dir`, `doc`, and `apropos` return nothing for a lib that was never
  required.
- **`source` is not a decompiler.** It reads the defining file from the
  classpath; a compiled or generated var has no source to show.
- **Use `resolve`, not `eval`.** `(resolve 'sym)` and `var-get` answer what a
  name means here without evaluating arbitrary code.
- **Do not `alter-var-root` to experiment.** It changes the running program
  without a file; edit the source and reload instead.
- **Keep the expression small.** A large form at the prompt is hard to
  reproduce; bind the input first, then call the function.
- **Remove investigation taps.** A tap left in place keeps printing, keeps a
  reference, and can change timing in the program under test.
