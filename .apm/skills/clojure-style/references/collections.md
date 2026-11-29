# Collections

Vectors, maps, sets, destructuring, and sequence handling. The checked
destructuring directives added in Clojure 1.13 are in `clojure-versions`; this
file covers the baseline forms.

## Sequences and vectors

Use vectors for sequences of data, not quoted lists. Vectors give O(1)
indexing, efficient `conj`, and better library support.

```clojure
;; good
[1 2 3]

;; bad: a list used as a plain container
'(1 2 3)
```

Prefer literal syntax: `[1 2 3]`, `{:a 1}`, `#{1 2 3}`. Use `hash-set` when
the values are computed at runtime; a literal set with duplicate runtime
values throws.

```clojure
[1 2 3]
#{1 2 3}
(hash-set (func1) (func2))   ; values determined at runtime

;; bad
(vector 1 2 3)
(hash-set 1 2 3)
#{(func1) (func2)}           ; throws if the two calls return the same value
```

Use `vec` to turn a sequence into a vector, not `(into [] xs)`.

```clojure
(vec some-seq)

;; bad
(into [] some-seq)
```

Use `list*` instead of nested `cons`.

```clojure
(list* 1 2 3 [4 5])

;; bad
(cons 1 (cons 2 (cons 3 [4 5])))
```

## Maps

Use keywords for map keys: they are interned, stand out visually, and look
themselves up in a map.

Retrieve values with the keyword: `(:k m)`. `(m :k)` throws a
`NullPointerException` when `m` is `nil`.

```clojure
(:name m)

;; more verbose than necessary
(get m :name)

;; bad
(m :name)
```

## Destructuring

Destructure instead of indexing.

```clojure
(let [[x y] point]
  (process x y))

;; bad
(process (nth point 0) (nth point 1))
```

Destructuring reads a missing position as `nil`, while `nth` throws. Use the
rewrite when the collection is known to be long enough, or when `nil` is an
acceptable result.

## Collections as functions

Collections are functions of their elements, and a set is the clearest
membership predicate.

```clojure
(filter #{:a :e} coll)

(remove #{1} [0 1 2 3])
(count (filter #{\a \e \i \o \u} "mary had a little lamb"))
```

## Empty checks

Use `seq` as the empty check for sequences (nil punning). On Clojure 1.12+
with a counted collection, `empty?` is more efficient, so use it when the value
is known to be counted.

```clojure
(defn print-seq [xs]
  (when (seq xs)
    (prn (first xs))
    (recur (rest xs))))

;; bad: `rest` produces a seq, so `seq` is the check that follows it
(defn print-seq [xs]
  (when-not (empty? xs)
    (prn (first xs))
    (recur (rest xs))))
```

`(when-not (empty? xs) ...)` is still fine for a vector or another counted
collection; it is this recursive example that stops being counted after the
first step.

## Transients and host collections

Avoid transients outside benchmarked hot paths. Avoid host collections and
arrays except at interop or performance boundaries.
