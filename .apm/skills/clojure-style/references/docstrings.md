# Docstrings

Documenting vars with docstrings: placement, content, and formatting.

Prefer a docstring over `:doc` metadata whenever the form supports one
(`def`, `defn`, `defmacro`, `ns`, ...). Document private vars too when the
behaviour is not obvious.

## Placement

Put the docstring after the function name and before the argument vector.

```clojure
(defn foo
  "Returns the foo for `x`."
  [x]
  (bar x))

;; bad: this string is a body form, not documentation
(defn foo [x]
  "Returns the foo for `x`."
  (bar x))
```

`defprotocol` methods are the exception: their docstrings come after the
argument vector.

```clojure
(defprotocol MyProtocol
  "Protocol docstring."
  (foo [this x y z]
    "Method docstring."))
```

## Content

- The first line is a complete, capitalised sentence. It is what editors show
  as a summary.
- Use Markdown; cljdoc and similar tools render it.
- Wrap positional arguments in backticks: `` `frob` ``.
- Wrap var references in backticks; use `[[var]]` for a link.
- Write well-formed sentences with capitalisation and punctuation.
- No leading or trailing whitespace inside the string.
- Indent continuation lines by two spaces so `clojure.repl/doc` prints them
  correctly.

````clojure
(defn frobnitz
  "Computes the frobnitz of `coll`.

  Supported options in `opts`:

  | key        | description |
  | ---------- | ----------- |
  | `:fast?`   | Skip validation; default: `false` |

  Example:

  ```clojure
  (frobnitz [1 2 3] {:fast? true})
  ```"
  [coll opts]
  ...)
````

Comments and annotations are in [comments.md](comments.md); library metadata
is in [metadata.md](metadata.md).
