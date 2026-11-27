# Edit loop

How to run the tool in an agent session: locate it, choose an address, preview,
edit, and read each failure. The command surface is in
[form-cli.md](form-cli.md); how an address matches in
[addressing.md](addressing.md); payloads and refusals in
[payloads.md](payloads.md); pair sides in [pairs.md](pairs.md).

## 1. Locate the script

Calling the script by path is the only supported invocation; a bare `form` is
not on `PATH` and the bit is not executable on purpose. Resolve the skill
directory once per session — the `Locate the script` list in `SKILL.md` maps
each harness to it — and write the literal path into every command:

```bash
bb /absolute/path/to/clojure-editing/scripts/form.clj check src/app/core.clj
```

Claude Code pre-approves exactly `bb ${CLAUDE_SKILL_DIR}/scripts/form.clj …`
through the `allowed-tools` frontmatter; an `SKILL_DIR=…` prefix or the
`form()` shorthand from the Examples in [form-cli.md](form-cli.md) would not
match that rule and falls back to the normal permission prompt.

Never `cd` into the skill: a relative file argument is resolved against the
caller's directory, and the diff path is printed as given.

## 2. Read the file, then check it

Read the target with the editor's Read tool. Copy the form you want to change
verbatim; do not reconstruct it from memory, because `--at` is exact.

```bash
bb "$SKILL_DIR/scripts/form.clj" check src/app/core.clj
```

`ok src/app/core.clj` means it parses, is valid UTF-8, has one EOL kind, and
has no pair violation. Findings name a position; fix the file or the address
before editing. A check is cheap enough to run after every hand edit.

## 3. Choose the narrowest address

| situation                        | address                             |
| -------------------------------- | ----------------------------------- |
| a top-level definition or `ns`   | `--var name`                        |
| one exact form copied from Read  | `--at '(<form>)'`                   |
| one form on a line, hard to copy | `--line N`                          |
| a form inside a known scope      | `--in <name-or-form> --at '<form>'` |
| a form inside `#_`               | `--at '<form>' --include-uneval`    |

Start wide only when the scope is genuinely ambiguous. `--in process --at
'[x 1]'` fails when `process` contains two identical binding vectors; add
`--in '(let [x 1] (g x y))'` and the second level picks one. Each level must
match exactly once.

A `2` exit from `--at` lists every match with `file:row:col` and a preview.
Read that list; never edit the file to break the tie. Narrow the address
instead.

## 4. Preview the diff

Add `--dry-run` to the command you are about to run:

```bash
bb "$SKILL_DIR/scripts/form.clj" replace src/app/core.clj \
  --in handler --at '(send-email (:user req) (:msg req))' \
  --with '(retry 3 %0)' --dry-run
```

The diff is computed against the current bytes, so it includes cljfmt's
changes when formatting is on. The command writes nothing and exits 0. If the
diff shows a second hunk, the address was too wide or the payload too large.

## 5. Edit

Run the same command without `--dry-run`:

```bash
bb "$SKILL_DIR/scripts/form.clj" replace src/app/core.clj \
  --in handler --at '(send-email (:user req) (:msg req))' \
  --with '(retry 3 %0)'
```

The report is:

```text
matched: src/app/core.clj:11:3 (send-email (:user req) (:msg req))
--- a/src/app/core.clj
+++ b/src/app/core.clj
@@ ...
```

`matched:` must name the form you meant. If it names a neighbour, the address
was not exact; re-read the file before retrying.

## 6. Pick the operation

- `replace` swaps one form for one form. Use it for a body, a binding, a
  docstring, or a whole definition.
- `insert --before` and `insert --after` add siblings. In a map or binding
  vector, `--before` anchors the key and `--after` the value.
- `append` adds children at the end of the addressed collection. Address the
  vector or map, not the form that holds it.
- `remove` deletes the form; in a pair collection it deletes the key and its
  value together.

`insert` and `append` take one or more forms. `replace` takes exactly one; two
forms in a `replace` payload is exit 1 (the payload parses, the shape is
wrong). One full invocation per command is in the Examples section of
[form-cli.md](form-cli.md).

## 7. `%0` means "keep the anchor"

`replace` expands `%0` to the anchor's own text, verbatim. It is the safe way
to wrap a form:

```bash
--with '(retry 3 %0)'    # (send-email …) becomes (retry 3 (send-email …))
--with '(try %0 (catch Exception e (log e)))'
```

`%%` is a literal percent. There is no `%1`, no template language, and no
placeholder outside `replace`. `%0` inside a string, a comment, or `#_` does
not keep the anchor alive, so the tool refuses (`5`); put `%0` where it is code
or omit it. The full placeholder, payload, and guard rules are in
[payloads.md](payloads.md).

## 8. Read a refusal

A `5` is a decision, not a bug:

- `N comments and M #_ would be dropped` — the anchor or removal unit holds
  comments or `#_` that the new text would delete. Move them into the payload,
  or pass `--force` and accept one warning.
- `%0 is not live code` — the payload has `%0` only inside a string, comment,
  or `#_`. Fix the payload; `--force` drops the anchor.
- `insert --after anchors the key of a pair` — swap to `--before` or address
  the value.
- `remove anchors the key of a pair` — address the key, not the value.

`--force` clears only the preservation half. It never turns an ambiguous
address into a match and never changes a pair side.

## 9. Recover from an I/O failure

A `4` means nothing was written:

- `file changed since read; re-read and retry` — another process or a formatter
  wrote the file between the read and the rename. Re-read it, re-copy the
  address, and retry.
- `invalid UTF-8` — the file is not UTF-8; convert it deliberately.
- `target is not writable` — fix the mode first.
- `not a regular file` — address the file, not a directory or a device.

A `2` with no match after a `4` usually means the address belongs to the old
text.

## 10. Verification

After an edit, run `form check` on the file. After a token Edit (renaming a
symbol, changing a literal), run `form check` too. Then run the project's own
tests or lint, as the task requires.

A no-op `replace --with '%0'` prints `unchanged` and writes nothing; it is a
cheap way to prove that an address is exact without touching the file.

## Embedding in a project

The project `AGENTS.md` needs one short paragraph:

```text
Structural edits go through the clojure-editing skill's form script: address
one form, send the new text. Token edits go through Edit, then run
`bb <skill>/scripts/form.clj check <file>`. A non-zero exit means fix the
address or the payload, not bypass the tool.
```

An optional `PostToolUse` hook on `Edit` and `Write` for `*.clj`, `*.cljs`,
and `*.cljc` can run `check` on the file. When `bb` or the script is missing,
warn once per session and stay silent afterwards. Do not add parinfer: it
rewrites from indentation and hides the real error.

## Maintainer checks

The skill ships its own tests; they are not installed into the project.

```bash
bb --config "$SKILL_DIR/scripts/bb.edn" run test   # primitives
mise run clojure-editing:test                      # unit tests + golden cases
```

The golden runner targets the source tree under `.apm/skills/`, not the
deployed copy, and `--update` refuses a case whose exit code changed.
