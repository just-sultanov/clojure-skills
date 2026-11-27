# Vars and state

Defining vars, forward references, and coordinated state.

## Vars

Do not define vars inside functions.

```clojure
;; very bad
(defn foo []
  (def x 5)
  ...)
```

Change an existing var with `alter-var-root`, not a second `def`.

```clojure
(def thing 1)
(alter-var-root #'thing (constantly nil))
```

Do not shadow `clojure.core` names with local bindings; inside the body the
core name then has to be fully qualified.

Use `declare` when a forward reference is genuinely needed; prefer ordering
definitions top-down instead.

```clojure
(declare process-children)
```

Namespace-manipulating calls such as `require` and `refer` belong in the
REPL. Source files declare dependencies in the `ns` form.

## Mutation

Refs, agents, `io!`, and `alter-var-root` are JVM Clojure. ClojureScript has
atoms but no STM, agents, or `io!`; see [dialects.md](dialects.md).

### Refs

Wrap I/O in `io!` so accidental use inside a transaction fails loudly.
Prefer `alter` over `ref-set`. Keep transactions small, and avoid mixing
short and long transactions on the same ref.

```clojure
(io! (spit path content))

(dosync (alter r + 5))   ; not (dosync (ref-set r 5))
```

### Agents

Use `send` for CPU-bound actions and `send-off` for anything that may block.

```clojure
(send agent-a + 42)

(send-off agent-b (fn [state] (assoc state :data (slurp url))))
```

### Atoms

Do not update atoms inside `dosync`; the update runs on every retry. Prefer
`swap!` over `reset!`.

```clojure
(swap! a + 5)

;; not as good
(reset! a 5)
```
