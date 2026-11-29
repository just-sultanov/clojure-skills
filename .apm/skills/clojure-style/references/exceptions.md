# Exceptions

Throwing, carrying data, and closing resources.

## Throwing

Reuse standard exception types. Use `ex-info` when the error carries data.

```clojure
(throw (ex-info "Invalid input" {:value x :reason :negative}))
(throw (IllegalArgumentException. "x must be positive"))
```

Use `:pre` and `:post` only for internal invariants, not for external input:
they throw `AssertionError` and are compiled away when `*assert*` is false.
Validate a boundary with `ex-info` or `IllegalArgumentException`; the rule is
in [functions.md](functions.md).

## Resources

On the JVM, prefer `with-open` over `try`/`finally` for resources.

```clojure
(with-open [rdr (clojure.java.io/reader "file.txt")]
  (slurp rdr))

;; bad: verbose and easy to get wrong
(let [rdr (clojure.java.io/reader "file.txt")]
  (try
    (slurp rdr)
    (finally
      (.close rdr))))
```

## Catching

On the JVM, never catch `Throwable`; catch the specific exception class.
Catch a specific `Error` only when the situation genuinely requires it.

```clojure
(try
  (foo)
  (catch clojure.lang.ExceptionInfo ex ...)
  (catch AssertionError err ...))

;; bad
(catch Throwable t ...)
```

ClojureScript catches `js/Error` or `:default`; other dialects catch their
host's error type; see [dialects.md](dialects.md).
