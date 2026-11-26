# Functions

How to shape a function definition, from <https://guide.clojure.style>. For
argument indentation see [layout.md](layout.md).

## Basic shape

Put the docstring after the function name, the argument vector next, and the
body indented two spaces. When there is no docstring, the argument vector may
share the name's line.

```clojure
(defn foo
  "Does the foo."
  [x]
  (bar x))

;; also fine without a docstring
(defn foo [x]
  (bar x))

;; bad: argument vector on the name line, body on the same line as the vector
(defn foo
  [x] (bar x))
```

A short body may share the argument vector's line.

```clojure
(defn foo [x] (bar x))
```

## Multiple arities

Align each arity form with its parameters and order arities from fewest to most
arguments.

```clojure
(defn foo
  "I have two arities."
  ([x]
   (foo x 1))
  ([x y]
   (+ x y)))
```

The common shape is a fully specifying K-arity, smaller arities that partially
apply it, and larger arities that fold it over varargs. An exception to strict
ordering is acceptable when the other arities are applications of the K-arity,
but unordered arities with no reason are not.

## Multimethods

Keep the dispatch value on the same line as the function name.

```clojure
(defmethod foo :bar [x] (baz x))

(defmethod foo :bar
  [x]
  (baz x))

;; bad
(defmethod foo
  :bar
  [x]
  (baz x))
```

## Size

- Avoid functions longer than 10 lines of code; aim for under 5.
- Avoid more than three or four positional parameters. Prefer a map of options.

```clojure
;; good
(defn create-user [{:keys [name email role admin?]}]
  ...)

;; bad: callers must remember the order
(defn create-user [name email role admin?]
  ...)
```

## Pre and post conditions

Express argument and result checks as `:pre` and `:post` conditions rather than
branches inside the body.

```clojure
;; good
(defn foo [x]
  {:pre [(pos? x)]}
  (bar x))

;; bad
(defn foo [x]
  (if (pos? x)
    (bar x)
    (throw (IllegalArgumentException. "x must be positive!"))))
```

Prefer higher-order functions over hand-written `loop`/`recur` when the
operation maps, filters, or reduces.
