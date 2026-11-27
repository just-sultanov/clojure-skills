# Reloading namespaces

Loading a namespace, entering it, reloading an edited file, and handling the
state a reload leaves behind. Starting a session is in [start.md](start.md);
`deps.edn` changes are in `clojure-deps`.

## Ground rules

- **Reload from the file.** `require :reload` re-evaluates the source;
  retyping a definition at the prompt is a different change that the next
  session will not have.
- **`ns` marks the namespace loaded.** The `ns` macro records its name in
  `*loaded-libs*`, so entering `(ns foo)` before the file is loaded makes a
  later `require` skip it. Require first, or force with `:reload`.
- **Reload replaces vars, not state.** `defonce`, atoms, caches,
  connections, and running threads keep their values.
- **A record or protocol is a class.** Reloading `defrecord`, `deftype`, or
  `defprotocol` creates a new class; a value created before the reload is not
  an `instance?` of the redefined type. Restart after changing their shape.
- **A deleted var stays interned.** Reload does not remove a var that is no
  longer in the file; remove it with `ns-unmap` or restart.
- **Reload the smallest set.** `:reload` for one file; `:reload-all` when a
  dependency changed, because it re-runs every lib that the target loads.

## Load and enter

```clojure
(require '[my.app.core :as core])   ; load the file, record the lib
(in-ns 'my.app.core)                ; switch, without referring clojure.core
(clojure.core/refer-clojure)        ; only if the namespace is fresh
```

- `require` is idempotent: a second call with no flag does nothing. It
  returns `nil` and prints nothing on success.
- `in-ns` does not refer `clojure.core`, so `defn` is unresolved in a
  namespace that `in-ns` just created. `ns` does refer it, but also marks the
  namespace loaded.
- Do not enter a project namespace before its file is loaded. `(ns foo)`
  creates an empty namespace and marks it loaded; `(require 'foo)` then skips
  the file, and the vars stay missing.
- `:as` and `:refer` are options of `require`, not of `in-ns`; set them in
  the `require` form or in the file's `ns`.

## Reload

```clojure
(require 'my.app.core :reload)       ; re-read the file
(require 'my.app.core :reload-all)   ; also re-read what it requires
(require 'my.app.core :verbose)      ; show every load, alias, and refer
```

| Flag          | Effect                                                            |
| ------------- | ----------------------------------------------------------------- |
| `:reload`     | force the named libs even if already loaded                       |
| `:reload-all` | implies `:reload`, and reloads libs loaded directly or indirectly |
| `:verbose`    | print each load, alias, and refer                                 |

The flags apply to every lib in the same `require` call. `:as-alias` libs are
not loaded, so the reload flags have no effect on them.

A working session:

```text
user=> (require '[my.app.core :as core])
nil
user=> (in-ns 'my.app.core)
#object[clojure.lang.Namespace 0x... "my.app.core"]
my.app.core=> (core/handle {:op :ping})
{:ok true}
;; edit src/my/app/core.clj
my.app.core=> (require 'my.app.core :reload)
nil
my.app.core=> (core/handle {:op :ping})
{:ok true, :version 2}
```

## Stale state

Reloading re-evaluates the top-level forms; it does not reconcile the world:

- **`defonce` is the intended exception.** Its root binding survives, which
  is why it is used for a scheduler or a connection. Every other `def` is
  recomputed.
- **Derived values keep the old input.** A `def` computed from another var
  is recomputed on reload, but a value captured in a closure, a `delay`, or a
  `memoize` cache is not. Clear the cache or restart.
- **Threads keep the old function.** A `future`, agent, or server holding a
  function value keeps running the old code; code that calls through the var
  sees the new definition. Restart the thread when in doubt.
- **Protocol and record identity changes.** See the ground rule: restart the
  JVM after changing the fields or protocol implementations of a record.
- **Removed vars remain.** Run `(ns-unmap 'my.app.core 'old-var)`, or
  restart, when a name disappears from the file.
- **AOT hides the source.** When the namespace is AOT-compiled on the
  classpath, reloading the `.clj` may not replace the loaded class; remove
  the compiled output or restart.

For a dependency-aware reload of many namespaces, `clojure.tools.namespace`
tracks changed files and reloads them in order; it can be added with
`add-lib` for a session. For one or two files, `:reload` is enough.

## Verify

A reload that prints nothing has not been verified. Confirm it:

```clojure
(source my.app.core/handle)   ; the new body, if source is on the classpath
(my.app.core/handle {:op :ping})   ; the new behavior
```

Then run the project's tests for the namespace, which is the check that
survives the session.

## Rules

- **Require before entering.** The order is `require`, then `in-ns`; the
  reverse marks the namespace loaded and leaves it empty.
- **Do not use `ns` at the prompt to switch.** It refers `clojure.core` but
  also marks the lib loaded; use `in-ns` and `refer-clojure` instead.
- **Prefer `:reload`.** `:reload-all` can re-run initialization and side
  effects in namespaces you did not edit.
- **Restart for structural changes.** Protocol, record, type, and macro
  changes are not reliably reloadable; a restart is cheaper than debugging
  the mismatch.
- **Keep reloads reproducible.** A fix that needs three manual steps at the
  prompt belongs in a test or a dev function in the project.
