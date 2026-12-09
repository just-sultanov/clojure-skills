# Layout

Where the tool places inserted forms and what a removal takes with it. Pair
sides are in [pairs.md](pairs.md); the guard in [payloads.md](payloads.md);
the pipeline in [results.md](results.md).

One formula applies to the collection that holds the anchor; columns are
1-based:

```text
indent(C) = the column of C's first child, when that child starts on the line
             of C's opening bracket;
             otherwise the column of C's opening bracket + 2.
```

The whitespace before `C` is copied verbatim; the inserted columns are spaces.
This formula places inserted forms and `append` children only. `replace`
writes the payload's own text, indentation included, so a payload must be
indented the way the file should read.

| collection                    | anchor               | placement                                                                                                                                                        |
| ----------------------------- | -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| top level                     | any                  | above (`--before`) or below (`--after`), separated by exactly one blank line; no blank line before the first or after the last form                              |
| list, vector, set             | any                  | multiline `C`: the new form on its own line at `indent(C)`; single-line `C`: one space from its neighbour                                                        |
| map, binding vector           | key or value         | the whole pair at `indent(C)`: above for `--before` on the key, below for `append` or `--after` on the value; a single-line `C` stays single-line with one space |
| empty `[]`, `()`, `#{}`, `{}` | -                    | no padding: `[x]`, `(x)`, `#{x}`, `{:a 1}`                                                                                                                       |
| any                           | trailing `;` comment | after the comment's newline, never between the form and its `;`                                                                                                  |
| any                           | preceding comment    | before the comment, so it stays with the anchor                                                                                                                  |

A `ns` `:require`, `:import`, or `:refer-clojure` group is a _list_ of separate
libspec forms — `(:require [a] [b])` — not a vector of vectors. Address a single
libspec (`--at '[a]'`) to insert beside it, or the whole group to `append`
inside it.

`append` places the new children after the last child of the addressed
collection, using the same table, so a multiline vector grows by one row at
its own indent.

`remove` changes one unit:

| removed node              | what goes with it                                                                                                                         |
| ------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| single form, middle       | the form, the following whitespace run, and its end-of-line comment                                                                       |
| single form, last child   | the form, the preceding whitespace run, and its end-of-line comment                                                                       |
| single form, first child  | the form, the following run (the next child moves onto the bracket line), and its end-of-line comment                                     |
| pair                      | key, the whitespace between key and value, the value, then the row above that applies                                                     |
| top-level form            | the form, its following blank line, and its end-of-line comment; the blank line before it is kept as written (the last form takes it too) |
| the only form in the file | the form, its end-of-line comment, and the file becomes 0 bytes                                                                           |

A removed unit that contains a comment or `#_`, including an end-of-line
comment, needs `--force`.
