# form CLI

The contract of the script that ships with this skill: commands, flags, exit
codes, addressing, placeholders, the preservation guard, pair parity, layout,
the pipeline, and output. The edit loop is in [workflow.md](workflow.md).

## Invocation

```bash
bb "$SKILL_DIR/scripts/form.clj" <command> <file> [ADDR] [flags]
```

One self-contained babashka file, no `:deps`, no network, no state. It never
writes `.cpcache` or touches `~/.m2`. POSIX only: it copies POSIX modes,
follows symlinks, and moves with `ATOMIC_MOVE`.

The suffix selects the dialect: `.clj`, `.cljs`, and `.cljc` get `--var` and
parity; `.edn` parses and takes every operation except `--var`; any other
suffix is usage (3). `.bb` is not supported.

## Commands

```text
form check   <file>...
form replace <file> ADDR --with '<form>'
form insert  <file> ADDR (--before|--after) --with '<form>...'
form append  <file> ADDR --with '<form>...'
form remove  <file> ADDR
form --help
```

`ADDR` is exactly one of `--at`, `--line`, and `--var`; zero or two is usage
(3). `form` with no command prints the synopsis to stderr and exits 3 with
`run form --help`; `form --help` prints every command and flag to stdout and
exits 0.

`append` extends the addressed collection, which must be a list, vector, set,
map, or `#(...)`; the address of its parent is a usage error (3).

## Flags by operation

`R` required, `A` allowed, `-` usage error (3).

| operation | ADDR | `--in` (`--at` only) | `--with`      | `--before`/`--after` | `--dry-run` | `--no-format` | `--include-uneval` | `--force` |
| --------- | ---- | -------------------- | ------------- | -------------------- | ----------- | ------------- | ------------------ | --------- |
| `check`   | -    | -                    | -             | -                    | -           | -             | -                  | -         |
| `replace` | R    | A                    | R (one form)  | -                    | A           | A             | A                  | A         |
| `insert`  | R    | A                    | R (1+, no %0) | R (one)              | A           | A             | A                  | -         |
| `append`  | R    | A                    | R (1+, no %0) | -                    | A           | A             | A                  | -         |
| `remove`  | R    | A                    | -             | -                    | A           | A             | A                  | A         |

- `--in` repeats and requires `--at`; with `--line` or `--var` it is usage.
- `--with -` reads the payload from stdin; on a TTY that is usage with a hint.
  Write `--with=-1` when a payload starts with `-`.
- `%0` and `%%` exist only in `replace`; `insert` and `append` reject either.
- `--force` exists only for `replace` and `remove`, and clears only the
  preservation half of the refusal.
- `--include-uneval` lets `--at` and `--line` see inside `#_`; elsewhere it is
  a no-op.

## Exit codes

| code | meaning               | conditions                                                                                                                                                                                                                      |
| ---- | --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 0    | ok or unchanged       | the edit applied, the text was identical, `check` found nothing, `--help`, `--dry-run`                                                                                                                                          |
| 1    | parse or validation   | the source or payload does not parse, a `replace` payload has two forms, a new parity violation, mixed EOL, cljfmt failed                                                                                                       |
| 2    | no match or ambiguous | zero or several matches, a `--line` tie, a duplicate `--var`, a zero or several `--in` level, an empty file                                                                                                                     |
| 3    | malformed usage       | unknown flag or command, two addresses, `--in` without `--at`, a missing flag, a flag the operation does not use, an empty payload, `%0` outside `replace`, an empty address, `--line 0`, stdin on a TTY, an unsupported suffix |
| 4    | I/O                   | unreadable or unwritable target, invalid UTF-8, a file changed since read, a repointed symlink, a rename failure                                                                                                                |
| 5    | refused               | the preservation guard fires without `--force`, or a pair-position anchor is on the wrong side                                                                                                                                  |

Every diagnostic goes to stderr with the `form:` prefix; warnings read
`form: warning: …`. Product output goes to stdout. A message names the fix when
there is one (`; hint: …`). No stack traces; `FORM_DEBUG=1` adds the class,
message, stack, and the captured cljfmt streams.

## `--at`

Parse the value as exactly one form; zero or several is usage. The matcher is
tree equality over the written form. Whitespace, commas, and comments are never
significant; `#_` is skipped unless `--include-uneval`.

| tag               | written as                                   | comparison                         | notes                                             |
| ----------------- | -------------------------------------------- | ---------------------------------- | ------------------------------------------------- |
| token             | `foo`, `:k`, `1`, `"s"`, `nil`               | text equal                         | `1`, `01`, `1N`, `1.0` differ                     |
| regex             | `#"re"`                                      | text equal                         |                                                   |
| list, vector, set | `(…)`, `[…]`, `#{…}`                         | same tag, children in source order | sets are ordered, not multisets                   |
| map               | `{…}`                                        | same tag, children in source order | `{:a 1 :b 2}` ≠ `{:b 2 :a 1}`                     |
| namespaced map    | `#:a{…}`, `#::{…}`                           | qualifier text plus the inner map  | `#:a{:b 1}` ≠ `{:a/b 1}`                          |
| meta              | `^:private foo`                              | metadata and target                | the wrapper and its target are candidates         |
| quote family      | `'x`, `` `x ``, `~x`, `~@x`, `@x`, `#'x`     | wrapper plus child                 | `'x` is not `(quote x)`                           |
| reader macro      | `#js {}`, `#inst "…"`, `#t/x 1`, `#?`, `#?@` | tag plus children as written       | `#t/x` alone does not parse                       |
| fn                | `#(…)`                                       | as written; `%`, `%1` are tokens   | copy the whole `#(…)`; the body has no inner list |
| eval              | `#=(…)`                                      | wrapper plus child                 | never evaluated                                   |
| uneval            | `#_x`                                        | skipped by default                 | with the flag, its child is addressable           |

Zero matches is exit 2; when the text is a decimal integer and that line starts
a form, the message adds `; hint: did you mean --line N?`. Two or more matches
is exit 2 and lists every `file:row:col <preview>`; the tool never takes the
first.

## `--line`

1-based. Candidates are forms starting on that line; comments and whitespace
are not candidates. The shallowest depth wins; a tie is exit 2 with both
columns. No form on the line is exit 2, with a `--include-uneval` hint when the
only forms there are inside `#_`.

## `--var`

Matches top-level forms whose head is one of `def`, `defn`, `defn-`,
`defmacro`, `defmulti`, `defonce`, `defprotocol`, `deftype`, `defrecord`,
`definterface`, `definline`, plus `ns`. The name is the second significant
child; `:meta` is unwrapped on the form and on the name. Duplicate names are
exit 2. `defmethod` is not a var; address it with `--at`.

A `defn` inside `(do …)`, `(comment …)`, or any other form is not a var. A
top-level `#?` branch is a top-level scope, so in `.cljc` the same name in two
branches is ambiguous with both locations.

## `--in`

Each level is a name or an address. A name starts with a Clojure symbol
character and resolves like `--var`; anything else parses as one address and
matches like `--at`. The first level searches the file; each later level
searches the descendants of the previous match, excluding it. Every level must
match once: zero is exit 2 and says when the form exists outside the scope;
several list the matches.

## `%0`, `%%`, and the guard

`replace` expands the payload before parsing: `%0` becomes a sentinel and
`%%` a literal `%`, matched left to right (`%%0` is the literal `%0`). Nothing
else expands: `%`, `%1`, `%2`, and `%&` inside `#(…)` are untouched.

After parsing, a live sentinel token becomes the anchor's text verbatim,
comments and `#_` included. A sentinel that survived inside a string, comment,
or `#_` is restored to `%0`.

| operation                                    | guard fires when                            | `--force`                  |
| -------------------------------------------- | ------------------------------------------- | -------------------------- |
| `replace` without live `%0`                  | the anchor contains a comment or `#_`       | drop them, warn once       |
| `replace` with no live `%0` (only dead ones) | always: the anchor would vanish             | drop the anchor, warn once |
| `replace` with live `%0`                     | never                                       | n/a                        |
| `remove`                                     | the removal unit contains a comment or `#_` | drop them, warn once       |
| `insert`, `append`                           | never: they add                             | n/a                        |

The refusal is one line with the counts, the first location, and
`; pass --force to drop them`. A forced drop prints one
`form: warning: dropped … (--force)`.

## Pairs and parity

Pair collections are a map, a namespaced map's inner map, and the binding
vector of `let`, `loop`, `when-let`, `if-let`, `when-some`, `if-some`,
`with-open`, `binding`, `with-redefs`, and `with-local-vars`. Not pairs: `for`
and `doseq` modifiers, `letfn` binding lists, and `fn`/`defn` parameter
vectors.

Significant children are counted after dropping `#_`; a `#?@` node counts as
zero and a `#?` node as one. That is a blind spot: a `#?@` splice of an odd
number of forms is invisible, so parity is a heuristic and cannot prove a
`.cljc` binding vector valid.

Parity is scanned before and after the edit. Pre-existing violations print as
warnings and do not block; a violation the edit introduces is exit 1 with no
write. In a pair collection, `insert --before` anchors the key and
`insert --after` the value; `remove` anchors the key. The other side is exit 5
with `; hint: anchor the key` or `; hint: anchor the value`, which `--force`
does not clear. `append` must add a whole pair.

## Layout

One formula applies to the collection that holds the anchor; columns are
1-based:

```text
indent(C) = the column of C's first child, when that child starts on the line
            of C's opening bracket;
            otherwise the column of C's opening bracket + 2.
```

The whitespace before `C` is copied verbatim; the inserted columns are spaces.

| collection                    | anchor               | placement                                                                                                                                                        |
| ----------------------------- | -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| top level                     | any                  | above (`--before`) or below (`--after`), separated by exactly one blank line; no blank line before the first or after the last form                              |
| list, vector, set             | any                  | multiline `C`: the new form on its own line at `indent(C)`; single-line `C`: one space from its neighbour                                                        |
| map, binding vector           | key or value         | the whole pair at `indent(C)`: above for `--before` on the key, below for `append` or `--after` on the value; a single-line `C` stays single-line with one space |
| empty `[]`, `()`, `#{}`, `{}` | -                    | no padding: `[x]`, `(x)`, `#{x}`, `{:a 1}`                                                                                                                       |
| any                           | trailing `;` comment | after the comment's newline, never between the form and its `;`                                                                                                  |
| any                           | preceding comment    | before the comment, so it stays with the anchor                                                                                                                  |

`append` places the new children after the last child of the addressed
collection, using the same table, so a multiline vector grows by one row at
its own indent.

`remove` changes one unit:

| removed node              | what goes with it                                                                                       |
| ------------------------- | ------------------------------------------------------------------------------------------------------- |
| single form, middle       | the form, the following whitespace run, and its end-of-line comment                                     |
| single form, last child   | the form, the preceding whitespace run, and its end-of-line comment                                     |
| single form, first child  | the form, the following run (the next child moves onto the bracket line), and its end-of-line comment   |
| pair                      | key, the whitespace between key and value, the value, then the row above that applies                   |
| top-level form            | the form, its following blank line, and its end-of-line comment; neighbours keep exactly one blank line |
| the only form in the file | the form, its end-of-line comment, and the file becomes 0 bytes                                         |

A removed unit that contains a comment or `#_` needs `--force`.

## Pipeline

| #   | stage       | action                                                         |
| --- | ----------- | -------------------------------------------------------------- |
| 1   | read        | regular file, bytes, strict UTF-8 (`CodingErrorAction/REPORT`) |
| 2   | BOM         | strip `EF BB BF`, remember to restore it                       |
| 3   | EOL         | snapshot LF, CRLF, or none; reject a mix (exit 1)              |
| 4   | parse       | all forms, plus the baseline parity for `.clj`/`.cljs`/`.cljc` |
| 5   | address     | resolve the address and every `--in` level                     |
| 6   | payload     | expand `%0`/`%%`, parse; `insert`/`append` reject both         |
| 7   | guard       | the parsed-payload preservation check                          |
| 8   | apply       | edit the text span                                             |
| 9   | re-parse    | the result must parse                                          |
| 10  | parity      | only a new violation fails                                     |
| 11  | cljfmt      | only if the original was clean and `--no-format` is absent     |
| 12  | restore     | EOL, BOM, final-newline rule                                   |
| 13  | concurrency | re-stat size, mtime, file key, resolved path, link text        |
| 14  | write       | atomic move with the target's POSIX mode                       |
| 15  | report      | `matched:`, unified diff, `unchanged`, or `dry-run`            |

`check` runs steps 1-4 and reports; it never formats, edits, or writes.
`--dry-run` runs through the report and skips the write.

## Output and check

- Echo: `matched: <file>:<row>:<col> <preview>`, preview capped at 60
  characters, multiline forms collapsed to one line.
- Diff: `--- a/<path>`, `+++ b/<path>` with the path as given, three context
  lines, hunk headers. Identical text prints `unchanged` only. The printed
  diff is capped at 40 lines plus `… N more lines`.
- `--dry-run` prints the diff and `dry-run: not written`; an unchanged edit
  prints `unchanged` only.
- `form check <file>...` streams `ok <file>` or `file:row:col: <message>` per
  file, then `check: <N> files, <M> findings`. It continues after a failure,
  exits 4 if any file cannot be read, else 1 for findings, else 0.

## Files

- Invalid UTF-8 is exit 4 with no write; a Latin-1 file must not become
  U+FFFD.
- A BOM is stripped before parsing and restored before the write.
- Mixed EOL is exit 1 with `normalize the file first`.
- A uniform CRLF file is converted back exactly; the final newline is
  preserved (a file without one keeps that; a file that becomes empty is 0
  bytes).
- A symlink is resolved first, so the target is written and the link stays.
- The write is atomic: a temp file in the target's directory, the target's
  POSIX mode copied, `ATOMIC_MOVE` with a `REPLACE_EXISTING` retry. Owner,
  group, ACLs, and xattrs are not copied; xattrs print one warning. Hard links
  break.
- A concurrent write is detected through size, mtime, file key, resolved path,
  and link text immediately before the rename; the edit is refused with exit 4
  and `file changed since read; re-read and retry`.

## cljfmt

On by default; `--no-format` opts out. It runs as the last step and only on a
file that was already clean: `cljfmt check -` with the original LF text, then
`cljfmt fix -` with the edited text when the check exits 0. A dirty file is
left as written, which keeps the diff minimal and a CRLF file from looking
dirty. A missing binary prints one warning and continues. Any other check
exit, a non-zero fix, or fix output that does not parse is exit 1 with
`nothing was written` and a `--no-format` hint. cljfmt's own streams are
captured and never printed unless `FORM_DEBUG=1`.

## Not in v1.0

No lint, rename, multi-file edit, daemon, state, content hashes, or cache. No
`wrap`, `raise`, `splice`, wildcard, `--count`, `--stdout`, `--edn`, `apply`,
`parse`, or clj-kondo verification yet. A token edit inside a form is Edit's
job, followed by `form check`.
