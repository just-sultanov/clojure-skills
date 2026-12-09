# Payloads and the guard

What `--with` may carry, `%0` and `%%`, and when the tool refuses to write.
How to build a call is in [commands.md](commands.md); pair sides in
[pairs.md](pairs.md); what a run prints in [results.md](results.md).

## `%0` and `%%`

`replace` scans the payload before parsing: `%0` and `%%` each become a
private sentinel, matched left to right (`%%0` is the literal `%0` in live
code). Nothing else expands: `%`, `%1`, `%2`, and `%&` inside `#(…)` are
untouched.

After parsing, a live `%0` token becomes the anchor's text verbatim, comments
and `#_` included. A `%0` that survived inside a string, regex, comment, or
`#_` is restored to `%0`. `%%` is the escape for one `%` in live code, so
`(bar %%)` becomes `(bar %)`; inside a string, regex, comment, or `#_` it is
restored as `%%`, so `(format "%d%%" n)` keeps both percent signs. `%0` is the
safe way to wrap the anchor without retyping it:

```bash
--with '(retry 3 %0)'    # (send-email …) becomes (retry 3 (send-email …))
--with '(try %0 (catch Exception e (log e)))'
```

A no-op `replace --with '%0'` prints `unchanged` and writes nothing: a cheap
way to prove that an address is exact without touching the file.

`insert` and `append` reject `%0` and `%%` only as live tokens: inside a
string, a regex, or `#_` they are plain text.

## What a payload carries

A payload writes its forms, verbatim: a comment or `#_` inside a written form
travels with it, and anything outside the forms is dropped with one
`dropped … from the payload` warning. That warning concerns the payload alone
and never clears the guard, which reads the anchor: to keep a comment clear of
both, write it inside a payload form, or leave it outside the edited span (see
the table below). `replace` writes its one form, so a second form is exit 1 and
a trailing comment warns.

## The guard

| operation                     | guard fires when                                                               | `--force`                  |
| ----------------------------- | ------------------------------------------------------------------------------ | -------------------------- |
| `replace` without live `%0`   | the anchor contains a comment or `#_`                                          | drop them, warn once       |
| `replace` with only dead `%0` | always: the anchor would vanish                                                | drop the anchor, warn once |
| `replace` with live `%0`      | never                                                                          | n/a                        |
| `remove`                      | the removal unit contains a comment or `#_`, including its end-of-line comment | drop them, warn once       |
| `insert`, `append`            | never: they add                                                                | n/a                        |

The refusal is one line with the counts, the first location, and
`; pass --force to drop them`. A forced drop prints one
`clj-form: warning: dropped … (--force)`.

`--force` never turns an ambiguous address into a match and never changes a
pair side ([pairs.md](pairs.md)).
