# Macros

Macro rules from <https://guide.clojure.style>.

## Function first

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
(defn- emit-constructor [name fields]
  `(defn ~(symbol (str "make-" name)) [~@fields]
     (new ~name ~@fields)))

(defmacro defentity [name & fields]
  `(do
     (defrecord ~name [~@fields])
     ~(emit-constructor name fields)))
```

## Prefer syntax-quote

Syntax-quote qualifies symbols and makes the generated shape obvious.

```clojure
(defmacro when-not [test & body]
  `(when (not ~test)
     ~@body))
```

For a macro with body forms, set an indentation hint so editors indent it as a
body macro:

```clojure
(defmacro with-in-str
  "Runs `body` with `s` as standard input."
  {:style/indent 1}
  [s & body]
  ...)
```
