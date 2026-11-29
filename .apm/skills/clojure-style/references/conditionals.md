# Conditionals

Single-branch forms, `cond`, `condp`, `case`, and booleans.

## Single-branch forms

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

`when-not` also replaces `(if-not pred (do ...))`; do not keep a single-branch
`if-not` with a `do` body.

`if-let` and `when-let` bind the name only in the branch. Rewrite
`(let [x e] (if x a b))` only when `b` does not use `x`; otherwise the name
loses its binding in the else branch.

## `cond`

Use `:else` for the catch-all `cond` branch. Keep `cond` pairs short; use
comments or blank lines to separate long pairs.

```clojure
(cond
  (neg? n) "negative"
  (pos? n) "positive"
  :else    "zero")
```

## `condp` and `case`

When the predicate and expression are fixed, `condp` removes repetition.
When the tests are compile-time literals, `case` is better still.

`case` does not evaluate its test constants. A symbol is compared as that
symbol, not as the value of a var, and a list is grouping syntax rather than a
call. Rewrite `condp =` to `case` only when every test is a literal such as a
keyword, number, string, or character; named constants and expressions keep
`condp`.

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

## Booleans

A name ending in `?` returns a boolean; if you need a real boolean, use
`boolean`, not `(if x true false)`.

```clojure
(boolean (foo bar))

;; bad
(if (foo bar) true false)
```

Only `false` and `nil` are falsey, so the conversion is rarely needed.

Empty-sequence checks and comparisons live in
[collections.md](collections.md) and [strings-math.md](strings-math.md).
