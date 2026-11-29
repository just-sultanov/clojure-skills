# Functions

How to shape a function definition. Argument indentation is in
[layout.md](layout.md); records and types are in [records.md](records.md).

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

A short body may share the argument vector's line, as long as the name, the
vector, and the body are on that one line.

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

## Function literals

- `%` for a one-parameter literal, `%1` and `%2` when there are several.
- Do not wrap a function in an anonymous function: `(filter even? xs)`, not
  `(filter #(even? %) xs)`.
- Never put more than one form in `#(...)`; write `(fn [x] ...)` instead.
- Guidance, not a rule: `#(...)` usually reads more directly than
  `complement`, `partial`, or `comp` for a one-off call. Reach for the
  combinator when it names the operation or when `comp` builds a transducer.

```clojure
(filter even? (range 1 10))

(filter #(not (some-pred? %)) coll)
(map #(str/capitalize (str/trim %)) xs)

;; okay, but an anonymous function is simpler
(filter (complement some-pred?) coll)
(map (partial + 5) (range 1 10))

;; good: comp composes a transducer chain
(def xf
  (comp
   (filter odd?)
   (map inc)
   (take 5)))
```

## Higher-order functions

Prefer higher-order functions over hand-written `loop`/`recur` when the
operation maps, filters, or reduces.

```clojure
(map inc [1 2 3 4 5])

;; bad
(loop [xs [1 2 3 4 5] result []]
  (if (empty? xs)
    result
    (recur (rest xs) (conj result (inc (first xs))))))
```

## Size

- Guidance: a function past roughly 10 lines usually does more than one thing;
  aim for 3–5. Treat the number as a prompt to split, not a hard limit.
- Avoid more than three or four positional parameters. Prefer a map of options.

```clojure
;; good
(defn create-user [{:keys [user-name email role admin?]}]
  ...)

;; bad: callers must remember the order
(defn create-user [user-name email role admin?]
  ...)
```

## Pre and post conditions

Use `:pre` and `:post` for an internal contract: an invariant the caller
already guarantees, such as a private helper that only receives a positive
number. They throw `AssertionError` and are compiled away when `*assert*` is
false, so do not use them to validate external input. For a user, request, file,
or another process, throw `ex-info` or `IllegalArgumentException` as
[exceptions.md](exceptions.md) describes.

```clojure
;; good: an internal invariant
(defn foo [x]
  {:pre [(pos? x)]}
  (bar x))

;; good: external input is checked with an exception
(defn parse-port [value]
  (let [port (parse-long value)]
    (when-not (and port (<= 1 port 65535))
      (throw (ex-info "invalid port" {:value value})))
    port))
```
