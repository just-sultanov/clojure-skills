# Java interop and errors

Interop and error-handling rules from <https://guide.clojure.style>.

## Java interop

Use the sugared forms.

```clojure
(java.util.ArrayList. 100)  ; not (new java.util.ArrayList 100)
(Math/pow 2 10)             ; not (. Math pow 2 10)
(.substring "hello" 1 3)    ; not (. "hello" substring 1 3)
Integer/MAX_VALUE           ; not (. Integer MAX_VALUE)
(.someField some-object)    ; not (. some-object someField)
```

Prefer `clojure.string` over `String` methods, and `clojure.math` over
`java.lang.Math`. Both are portable across Clojure dialects and avoid
reflection.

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

Prefer `with-open` over `try`/`finally` for resources.

```clojure
(with-open [rdr (clojure.java.io/reader "file.txt")]
  (slurp rdr))
```

Never catch `Throwable`; catch the specific exception class. Catch a specific
`Error` only when the situation genuinely requires it.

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
