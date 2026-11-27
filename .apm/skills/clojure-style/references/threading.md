# Threading

`->` and `->>`, and when their parentheses are redundant.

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

Align the steps under the first step; see [layout.md](layout.md).

Drop parentheses around threading steps that take no arguments.

```clojure
(-> x fizz :foo first frob)

;; unnecessary clutter
(-> x (fizz) (:foo) (first) (frob))
```

Parentheses are required only when a step takes arguments beyond the
threaded value.
