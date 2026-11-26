# Layout

Formatting rules from <https://guide.clojure.style>. Apply them to changed
forms; run `cljfmt` for the mechanical parts.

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

Drop parentheses around threading steps that take no arguments.

```clojure
(-> x fizz :foo first frob)

;; unnecessary clutter
(-> x (fizz) (:foo) (first) (frob))
```

## Whitespace and punctuation

- Spaces for indentation; no hard tabs.
- One space separates text from an opening or closing bracket:
  `(foo (bar baz) quux)`, not `(foo(bar baz)quux)` and not `(foo ( bar baz ) quux)`.
- No commas between elements of sequential literals: `[1 2 3]`, `(1 2 3)`.
- Commas are optional in maps; use them only to improve readability on one
  line.
- Unix line endings.
- End every file with exactly one newline.
- No trailing whitespace.

## Trailing parentheses

Gather closing parentheses onto the last line. A rich `(comment ...)` block is
the exception: its closing paren may sit on its own line so the last form stays
easy to evaluate.

```clojure
(when something
  (something-else))

(comment
  (range 5)
  (= *1 *2)
  )
```

## Blank lines

- One empty line between top-level forms.
- Related `def`s may be grouped with no blank lines.
- No blank lines inside a function or macro definition. An exception is
  separating pairs in a long `cond` or `let`.

```clojure
;; good
(def min-rows 10)
(def max-rows 20)

(defn fibo-iter
  ([n] (fibo-iter 0 1 n))
  ([curr nxt n]
   (cond
     (zero? n) curr
     :else (recur nxt (+' curr nxt) (dec n)))))
```

A function long enough to want internal blank lines is usually a function that
should be split.

## Files and namespaces

One file per namespace and one namespace per file. Do not use `in-ns` or a
second `ns` form to host another namespace in the same file.
