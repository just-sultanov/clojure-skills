# JVM interop and errors

Java interop and error-handling rules from <https://guide.clojure.style>.
This is JVM guidance; for host interop in other dialects, see
[dialects.md](dialects.md).

## Java interop

Use the sugared forms.

```clojure
(java.util.ArrayList. 100)  ; not (new java.util.ArrayList 100)
(Math/pow 2 10)             ; not (. Math pow 2 10)
(.substring "hello" 1 3)    ; not (. "hello" substring 1 3)
Integer/MAX_VALUE           ; not (. Integer MAX_VALUE)
(.someField some-object)    ; not (. some-object someField)
```

Prefer `clojure.string` over `String` methods. On the JVM, prefer
`clojure.math` over `java.lang.Math`; both avoid reflection. ClojureScript
uses `cljs.math` or `js/Math`, and other dialects expose their host's math
library.

```clojure
(str/join ", " ["apple" "banana"])
(clojure.math/pow 2 5)
```

## Exceptions

Reuse standard exception types. Use `ex-info` when the error carries data.

```clojure
(throw (ex-info "Invalid input" {:value x :reason :negative}))
(throw (IllegalArgumentException. "x must be positive"))
```

On the JVM, prefer `with-open` over `try`/`finally` for resources.

```clojure
(with-open [rdr (clojure.java.io/reader "file.txt")]
  (slurp rdr))
```

On the JVM, never catch `Throwable`; catch the specific exception class. Catch
a specific `Error` only when the situation genuinely requires it. ClojureScript
catches `js/Error` or `:default`; other dialects catch their host's error
type.

```clojure
(try
  (foo)
  (catch clojure.lang.ExceptionInfo ex ...)
  (catch AssertionError err ...))

;; bad
(catch Throwable t ...)
```

## Numeric and string helpers

- `inc` / `dec` instead of `+ 1` / `- 1`.
- `pos?` / `neg?` / `zero?` instead of comparisons with zero.
- Variadic comparisons instead of `and`: `(< 5 x 10)`.
- `boolean` when a real `true`/`false` is required.
