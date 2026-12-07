# Core additions in 1.13

Eight functions that replace a hand-written loop, helper, or interop check. All
are available in the current 1.13 alpha ([versions.md](versions.md)). All but
`assoc-some` carry `:added "1.13"` metadata, so `(:added (meta #'fn))` confirms
the gate.

## `some-vals`

Returns a map with only the non-`nil` values. Returns `nil` when nothing is
left, and accepts `nil` as the map.

```clojure
(some-vals {:a 1 :b nil})  ; {:a 1}
(some-vals {:a nil})       ; nil
(some-vals nil)            ; nil
```

Use it where `(into {} (remove (comp nil? val) m))` used to sit, and remember
that it can return `nil` rather than `{}`.

## `assoc-some`

Like `assoc`, but pairs whose value is `nil` are skipped. It takes any number
of key-value pairs and throws `IllegalArgumentException` on an odd trailing
argument.

```clojure
(assoc-some {:a 1} :b nil)  ; {:a 1}
(assoc-some {:a 1} :b 2)    ; {:a 1, :b 2}
(assoc-some {:a 1} :a nil)  ; {:a 1}
```

Use it where `(cond-> m (some? v) (assoc :k v))` or a `nil` check before
`assoc` used to sit. Unlike `some-vals`, it returns the map with or without the
addition; it never returns `nil`.

## `merge-deep` and `merge-deep-with`

`merge-deep` merges left to right and recurses when both values are maps;
otherwise the later value wins. `merge-deep-with` calls `f` on a leaf
conflict instead of taking the later value.

```clojure
(merge-deep {:a {:b 1}} {:a {:c 2}})       ; {:a {:b 1, :c 2}}
(merge-deep-with + {:a 1} {:a 2})          ; {:a 3}
(merge-deep-with + {:a {:x 1}} {:a {:x 2}}) ; {:a {:x 3}}
```

Only maps recurse; records are maps, so they merge like one. A vector or set
on either side is a leaf, so a vector replaces the earlier vector instead of
concatenating.

## `tap->`

Sends the value to every tap and returns it, where `tap>` returns the queue
result. It is the threading-friendly form.

```clojure
(-> m (update :n inc) tap-> (assoc :checked true))
```

The tap queue can still drop when full; `tap->` does not report it.

## `req!`

Like two-argument `get`, but throws when the key is absent. It pairs with the
checked destructuring directives when a lookup lives outside a binding form.

```clojure
(req! {:a 1} :a)  ; 1
(req! {:a 1} :b)  ; throws
```

It is the function behind `:keys!`, not a defaulting lookup: use `get` with a
default when absence is normal.

## `regex?`

Returns true when the value is a compiled `java.util.regex.Pattern`, false for
anything else, including a string.

```clojure
(regex? #"x")  ; true
(regex? "x")   ; false
```

Use it where `(instance? java.util.regex.Pattern x)` used to sit. It is a
predicate only: it does not compile a string, and it does not match.

## `clojure.walk/transform-keys`

Recursively transforms every map key with `f`. It lives in `clojure.walk`, not
in `clojure.core`, and `keywordize-keys` and `stringify-keys` now delegate to
it.

```clojure
(require '[clojure.walk :as walk])

(walk/transform-keys {:a {:b 1}} name)  ; {"a" {"b" 1}}
```

It walks every nested map, including maps inside vectors, so a key collision
after `f` loses an entry, just as in `into {}`.

## Confirming a gate

`(:added (meta #'some-vals))` returns `"1.13"`; the same check works for
`merge-deep`, `merge-deep-with`, `tap->`, `req!`, and `regex?`. `assoc-some`
reports `"1.13.0"` instead. `transform-keys` needs `clojure.walk` required
first. A `nil` means the var is older than the metadata convention or missing.
See [verification.md](verification.md).
