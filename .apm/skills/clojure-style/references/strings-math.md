# Strings, math, and numbers

Use `clojure.string` and `clojure.math` instead of host interop, and the
dedicated numeric helpers instead of arithmetic expressions. Examples use the
aliases from [namespaces.md](namespaces.md): `str` and `math`.

## Strings

Prefer `clojure.string` over `String` methods: it is portable across
dialects and avoids reflection.

```clojure
(str/join ", " ["apple" "banana" "orange"])

;; bad
(String/join ", " ["apple" "banana" "orange"])
```

ClojureScript joins the same way; its interop form is
`(.join (clj->js xs) ", ")`, which the namespace avoids.

## Math

Prefer `clojure.math` over `java.lang.Math`. It is available since Clojure
1.11 and avoids reflection.

```clojure
(math/pow 2 5)

;; ok, but not preferred
(Math/pow 2 5)
```

ClojureScript and the other dialects use their host's math and string
libraries; see [dialects.md](dialects.md).

## Numbers

- `inc` / `dec` instead of `+ 1` / `- 1`.
- `pos?` / `neg?` / `zero?` instead of comparisons with zero.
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
