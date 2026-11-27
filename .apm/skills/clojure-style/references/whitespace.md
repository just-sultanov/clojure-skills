# Whitespace and files

Tabs, brackets, commas, line endings, blank lines, and trailing parentheses.

## Tabs and bracket spacing

- Spaces for indentation; no hard tabs.
- One space separates text from an opening or closing bracket:
  `(foo (bar baz) quux)`, not `(foo(bar baz)quux)` and not
  `(foo ( bar baz ) quux)`.

## Commas

- No commas between elements of sequential literals: `[1 2 3]`, `(1 2 3)`.
- Commas are optional in maps; use them only to improve readability on one
  line: `{:name "Bruce Wayne", :alter-ego "Batman"}`.

## Line endings and trailing whitespace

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

One file per namespace and one namespace per file; see
[namespaces.md](namespaces.md). Do not use `in-ns` or a second `ns` form to
host another namespace in the same file.
