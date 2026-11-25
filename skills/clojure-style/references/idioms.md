# Idioms

Language-level choices from <https://guide.clojure.style>. Formatting lives in
[layout.md](layout.md); names in [naming.md](naming.md).

## Vars and state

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

Do not shadow `clojure.core` names with local bindings; it forces callers to
fully qualify the core name inside the function.

Use `declare` when a forward reference is genuinely needed; prefer ordering
definitions top-down instead.

```clojure
(declare process-children)
```

Namespace-manipulating calls such as `require` and `refer` belong in the REPL.
Source files declare dependencies in the `ns` form.

## Conditionals

Use the single-branch forms.

```clojure
;; good
(when pred
  (foo)
  (bar))

(if-let [result (foo x)]
  (something-with result)
  (something-else))

(when-let [result (foo x)]
  (do-something-with result))

(if-not pred (foo))
(when-not pred (foo) (bar))
(not= foo bar)

;; bad
(if pred (do (foo) (bar)))
(let [result (foo x)] (if result (something-with result) (something-else)))
(let [result (foo x)] (when result (do-something-with result)))
(if (not pred) (foo))
(when (not pred) (foo) (bar))
(not (= foo bar))
```

Use `:else` for the catch-all `cond` branch. Keep `cond` pairs short; use
comments or blank lines to separate long pairs.

```clojure
(cond
  (neg? n) "negative"
  (pos? n) "positive"
  :else    "zero")
```

When the predicate and expression are fixed, `condp` removes repetition.
When the tests are compile-time constants, `case` is better still.

```clojure
(condp = x
  10 :ten
  20 :twenty
  :dunno)

(case x
  10 :ten
  20 :twenty
  :dunno)
```

Leverage variadic comparisons instead of combining two.

```clojure
(< 5 x 10)          ; instead of (and (> x 5) (< x 10))
```

Use `seq` as the empty check for sequences (nil punning). On Clojure 1.12+ with
a counted collection, `empty?` is more efficient.

A name ending in `?` returns a boolean; if you need a real boolean, use
`boolean`, not `(if x true false)`.

## Functions and composition

- `%` for a one-parameter literal, `%1` and `%2` when there are several.
- Do not wrap a function in an anonymous function: `(filter even? xs)`, not
  `(filter #(even? %) xs)`.
- Never put more than one form in `#(...)`; write `(fn [x] ...)` instead.
- Prefer an anonymous function over `complement`, `comp`, and `partial` for
  ordinary calls. `comp` earns its place in transducer chains.

```clojure
(filter #(not (some-pred? %)) coll)
(map #(str/capitalize (str/trim %)) xs)

(def xf
  (comp
   (filter odd?)
   (map inc)
   (take 5)))
```

## Threading

Prefer `->` / `->>` to deep nesting. Use `->` when the value is the first
argument, `->>` when it is the last.

```clojure
(-> [1 2 3]
    reverse
    (conj 4)
    prn)

(->> (range 1 10)
     (filter even?)
     (map #(* 2 %)))
```

## Collections

- Use vectors for sequences of data, not quoted lists. Vectors give O(1)
  indexing, efficient `conj`, and better library support.
- Use keywords for map keys.
- Prefer literal syntax: `[1 2 3]`, `{:a 1}`, `#{1 2 3}`. Use `hash-set` when
  the values are computed at runtime; a literal set with duplicate runtime
  values throws.
- Destructure instead of indexing: `(let [[x y] point] ...)`, not `(nth point 0)`.
- Retrieve map values with the keyword: `(:k m)`. `(m :k)` throws on `nil`.
- Collections are functions of their elements: `(filter #{:a :e} coll)`.
- Use `vec` to turn a sequence into a vector, not `(into [] xs)`.
- Avoid transients outside benchmarked hot paths.
- Avoid Java collections and Java arrays except at interop or primitive
  performance boundaries.
- Use `list*` instead of nested `cons`.

```clojure
(list* 1 2 3 [4 5])
```

Use a set as a predicate when testing membership.

```clojure
(remove #{1} [0 1 2 3])
(count (filter #{\a \e \i \o \u} "mary had a little lamb"))
```

## Records and types

Use the generated constructors, not interop syntax. `map->Foo` exists only for
records, not `deftype`.

```clojure
(defrecord Foo [a b])
(deftype Bar [a b])

(->Foo 1 2)
(map->Foo {:a 3 :b 4})
(->Bar 1 2)

;; bad
(Foo. 1 2)
(Bar. 1 2)
```

Add a custom constructor when creation needs validation, and give it a
different name. Never override `->Foo`; callers rely on its behaviour.

```clojure
(defn make-foo
  [num]
  {:pre [(pos? num)]}
  (->Foo num))
```

## Mutation

### Refs

Wrap I/O in `io!` so accidental use inside a transaction fails loudly. Prefer
`alter` over `ref-set`. Keep transactions small, and avoid mixing short and
long transactions on the same ref.

```clojure
(io! (spit path content))

(dosync (alter r + 5))   ; not (dosync (ref-set r 5))
```

### Agents

Use `send` for CPU-bound actions and `send-off` for anything that may block.

### Atoms

Do not update atoms inside `dosync`; the update runs on every retry. Prefer
`swap!` over `reset!`.

## Metadata

Use the compact notation for boolean `true` flags: `^:private`, not
`^{:private true}`. Attach metadata to the right form; see
[naming.md](naming.md) for the `def` examples. Library-facing metadata is in
[documentation.md](documentation.md).
