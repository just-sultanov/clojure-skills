# Layout

Line width, indentation, and alignment. Whitespace, blank lines, and file
hygiene live in [whitespace.md](whitespace.md); the project's formatter settles
the mechanical parts, and its setup lives in `clojure-tooling`.

## Line width

Aim for 80 columns. Teams that agree may go to 100, and 120 is the hard
ceiling. Wrap at argument boundaries rather than mid-expression.

## Indentation

Bodies of `def` forms, binding forms (`let`, `loop`, `when-let`), and body
macros (`when`, `cond`, `case`, `with-*`, `->`, `->>`, `as->`, `cond->`)
indent by **two spaces**.

```clojure
;; good
(when something
  (something-else))

(with-out-str
  (println "Hello, ")
  (println "world!"))

;; bad: four spaces or one space
(when something
    (something-else))
```

## Function arguments

When arguments share the first line with the function name, align them
vertically under the first argument.

```clojure
;; good
(filter even?
        (range 1 10))

;; bad
(filter even?
  (range 1 10))
```

When the first line holds no arguments, indent arguments by **one space**.
This keeps a function call looking like the list literal it is.

```clojure
;; good
(filter
 even?
 (range 1 10))

(or
 ala
 bala
 portokala)

;; bad
(filter
  even?
  (range 1 10))
```

This is the community rule cljfmt calls
`:function-arguments-indentation :community` (the default).

## Binding and map alignment

Align `let`-style bindings vertically. Aligning values into columns is
acceptable when it improves readability, but never leave the second binding
at column zero or at an arbitrary indent.

```clojure
;; good
(let [thing "some stuff"
      another-thing "other stuff"]
  (foo thing another-thing))

;; acceptable
(let [thing         "some stuff"
      another-thing "other stuff"]
  (foo thing another-thing))

;; bad
(let [thing "some stuff"
  another-thing "other stuff"]
  (foo thing another-thing))
```

Maps follow the same rule.

```clojure
{:thing thing1
 :another-thing thing2}
```

## Threading alignment

Align the steps of `->` and `->>` under the first step.

```clojure
(->> (range)
     (filter even?)
     (take 5))
```

Threading forms themselves are covered in [threading.md](threading.md).
