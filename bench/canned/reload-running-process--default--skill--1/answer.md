Evaluate this in the running REPL (in any namespace):

```clojure
(require 'app.core :reload)
(app.core/label)   ; => "v2"
```

`require` alone is a no-op once the lib is loaded; `:reload` forces `src/app/core.clj` to be re-read and re-evaluated. The worker will see the new `label` because it calls through the var, which now points at the new function.

I verified the file itself evaluates to `v2` from a fresh JVM.

What a reload will **not** fix, and needs a restart (or explicit state surgery):

- **`defonce` state** — `(defonce label ...)`, atoms, caches, connections keep their old root value/binding. This is the classic case: the file changed, but `defonce` refuses to rebind. `ns-unmap` + re-require or a JVM restart is needed.
- **`defprotocol` / `defrecord` / `deftype` shape changes** — reloading creates a new class; values created before the reload are no longer instances of it. Restart.
- **Macro changes** — call sites already expanded in other namespaces keep the old expansion unless those namespaces are also reloaded (`:reload-all`).
- **A function value captured by the worker** — e.g. `(def f app.core/label)` or a thread/future started with the old function object. Calling through the var is fine; a captured value is not.
- **AOT-compiled classes on the classpath** — reloading the `.clj` may not replace the loaded class; remove build output or restart.
- **`deps.edn` changes** — new deps need a restart unless you use `add-lib`/`sync-deps`.

So: `(require 'app.core :reload)` fixes this `defn` change; a `defonce` value (or a protocol/record/type change) is the one that still requires a restart.