# Documentation

Docstrings, comments, annotations, and library metadata, from
<https://guide.clojure.style>.

## Docstrings

Prefer a docstring over `:doc` metadata whenever the form supports one
(`def`, `defn`, `defmacro`, `ns`, ...). Document private vars too when the
behaviour is not obvious.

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

### Content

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

## Comments

Make code self-explanatory first. A comment explains _why_, not _what_.

### Semicolon levels

| Semicolons | Use                                              |
| ---------- | ------------------------------------------------ |
| `;;;;`     | heading or major section                         |
| `;;;`      | top-level note outside a definition              |
| `;;`       | comment on a code fragment, on the line above it |
| `;`        | margin note at the end of a line                 |

Always put at least one space after the semicolons. Write comments as English
sentences: capitalised, punctuated, one space between sentences.

```clojure
;;;; Frob Grovel

;;; This section has important implications:
;;;   1. Foo.
;;;   2. Bar.

(defn fnord [zarquon]
  ;; If zob, then veeblefitz.
  (quux zot
        mumble ; Zibblefrotz.
        frotz))
```

Avoid a margin comment that leaves a hanging closing parenthesis.

```clojure
;; good
(defn foo [x]
  x) ; margin note

;; bad
(defn foo [x]
  x ; margin note
  )
```

Rich `(comment ...)` blocks are the exception; see [layout.md](layout.md).

### Rules

- No superfluous comments: `(inc counter) ; increments counter` adds nothing.
- Keep comments current; a stale comment is worse than none.
- Prefer `#_` to comment out a form, especially inside an expression.
- Refactor code instead of explaining why it is bad.

```clojure
(+ foo #_(bar x) delta)
```

## Annotations

Write `TODO`, `FIXME`, `OPTIMIZE`, `HACK`, and `REVIEW` on the line above the
relevant code, followed by a colon, a space, and a note.

```clojure
(defn calculate-total [order]
  ;; FIXME: This doesn't account for tax in all regions.
  (reduce + (map :price (:items order))))
```

- Indent continuation lines under the note text.
- Sign and date an annotation when its relevance may expire:
  `;; FIXME: ... (xz 13-1-31)`.
- An end-of-line annotation with no note is allowed only when the problem is
  obvious, e.g. `(sleep 100)) ; OPTIMIZE`.
- Document any custom annotation keyword in the project README.

| Keyword    | Meaning                                        |
| ---------- | ---------------------------------------------- |
| `TODO`     | Missing feature or functionality.              |
| `FIXME`    | Broken code that needs fixing.                 |
| `OPTIMIZE` | Slow or inefficient code.                      |
| `HACK`     | Questionable practice to refactor away.        |
| `REVIEW`   | Needs confirmation that behaviour is intended. |

## Library metadata

Use metadata so tools and users can see API history.

```clojure
(def ^{:added "0.5"} foo 42)

(ns foo.bar
  "A useful namespace."
  {:added "0.8"})

(defn ^{:deprecated "0.5"
        :superseded-by "bar"} foo
  "Use `bar` instead."
  (bar))
```

- `:added` — version a public API appeared in.
- `:changed` — version whose behaviour changed; use sparingly.
- `:deprecated` — version of deprecation, or `true` for unversioned software.
- `:superseded-by` — replacement name; qualify it when it lives elsewhere.
- `:see-also` — vector of related vars or namespaces.
- `:no-doc` — hide an internal namespace or var from generated API docs.
- `:style/indent` — CIDER-style indentation hint for a macro.

Omit the patch component in version metadata: `"0.5"`, not `"0.5.0"`.
