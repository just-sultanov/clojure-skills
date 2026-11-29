# Strings, math, and numbers

Use `clojure.string` and `clojure.math` instead of host interop, and the
dedicated numeric helpers instead of arithmetic expressions. Examples use the
aliases from [namespaces.md](namespaces.md): `str` and `math`.

## Strings

Prefer `clojure.string` over `String` methods: it is portable, works on
ClojureScript, and avoids reflection on untyped instance calls such as
`.toUpperCase`. A static call like `String/join` still reflects when an
argument's type is not inferable, as with a local of unknown type; `str/join`
removes that choice.

```clojure
(str/join ", " ["apple" "banana" "orange"])

;; bad
(String/join ", " ["apple" "banana" "orange"])
```

ClojureScript joins the same way; its interop form is
`(.join (clj->js xs) ", ")`, which the namespace avoids.

## Math

Prefer `clojure.math` over `java.lang.Math`. It is available since Clojure
1.11, gives primitive-friendly wrappers, and has a ClojureScript counterpart,
`cljs.math`. On a project below 1.11, keep `java.lang.Math`.

```clojure
(math/pow 2 5)

;; ok, but not preferred
(Math/pow 2 5)
```

ClojureScript uses `cljs.math` for math and also has `clojure.string`; the
other dialects use their host's standard library. See
[dialects.md](dialects.md).

## Numbers

- `inc` / `dec` instead of `+ 1` / `- 1`.
- `pos?` / `neg?` / `zero?` instead of comparisons with zero. These are
  numeric predicates: `zero?` throws on `nil`, and `(zero? 0.0)` is true while
  `(= 0.0 0)` is false. Use them when the value is already a number.
- Variadic comparisons instead of `and`: `(< 5 x 10)`.

```clojure
(inc x)
(dec x)
(pos? x)
(neg? x)
(zero? x)
(< 5 x 10)

;; bad
(+ x 1)
(- x 1)
(> x 0)
(< x 0)
(= x 0)
(and (> x 5) (< x 10))
```
