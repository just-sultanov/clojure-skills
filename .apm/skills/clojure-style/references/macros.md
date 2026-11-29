# Macros

When a function will not do, and how to keep the macro thin.

Write a function unless you need control over evaluation. Macros cannot be
passed to `map`, `filter`, or `comp`, and their internals are harder to test.

```clojure
;; good
(defn square [x]
  (* x x))

;; bad: nothing here needs a macro
(defmacro square [x]
  `(* ~x ~x))
```

## Design from the call site

Write the usage first, then implement the macro to support it. This keeps the
API small and readable.

```clojure
;; 1. Desired usage
(with-retry {:retries 3 :delay 1000}
  (fetch-data url))

;; 2. Implementation
(defmacro with-retry [{:keys [retries delay]} & body]
  ...)
```

## Keep the macro thin

Move the work into helper functions. Functions can be tested and composed;
macro bodies cannot.

```clojure
(defn- emit-constructor [entity-name fields]
  `(defn ~(symbol (str "make-" entity-name)) [~@fields]
     (new ~entity-name ~@fields)))

(defmacro defentity [entity-name & fields]
  `(do
     (defrecord ~entity-name [~@fields])
     ~(emit-constructor entity-name fields)))
```

## Prefer syntax-quote

Syntax-quote qualifies symbols and makes the generated shape obvious.

```clojure
(defmacro unless [test & body]
  `(when-not ~test
     ~@body))
```

For a macro with body forms, set an indentation hint so editors indent it as a
body macro:

```clojure
(defmacro with-input
  "Runs `body` with `s` as standard input."
  {:style/indent 1}
  [s & body]
  ...)
```
