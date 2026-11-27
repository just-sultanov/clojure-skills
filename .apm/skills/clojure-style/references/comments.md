# Comments

When to comment, the semicolon levels, and `TODO`-style annotations.

Make code self-explanatory first. A comment explains _why_, not _what_.

## Semicolon levels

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

Rich `(comment ...)` blocks are the exception; see
[whitespace.md](whitespace.md).

## Rules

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
