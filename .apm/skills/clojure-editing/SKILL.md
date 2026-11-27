---
name: clojure-editing
description: Structural Clojure editing with the bundled `form` CLI — use when replacing, inserting, appending or removing a whole form in a `.clj`, `.cljs`, `.cljc` or `.edn` file, when a hand edit left brackets or layout unbalanced, or when a file must be checked before or after an edit.
allowed-tools: Bash(bb ${CLAUDE_SKILL_DIR}/scripts/form.clj *)
---

# Clojure editing

Owns whole-form edits: the agent copies a form from Read, sends the new text,
and the tool owns brackets, layout, and validity. Token edits stay in Edit;
linting, renaming, and multi-file refactors belong to clj-kondo, clojure-lsp,
and the project's own tools. The CLI contract is in
[form-cli.md](references/form-cli.md); the edit loop and error recovery are in
[workflow.md](references/workflow.md).

## Ground rules

- **One form, one call.** Address exactly one form; an ambiguous address is an
  error, never a first-match pick.
- **Copy the address from Read.** `--at` compares trees, not reader values:
  whitespace, commas, and comments do not matter, but tokens, order, and
  wrapper tags do.
- **Never balance brackets by hand.** If a call fails, the address or the
  payload is wrong; fix that instead of editing around the tool.
- **Do not `cd` into the skill.** File arguments and diff paths belong to the
  caller's directory; invoke the script by absolute path.
- **Formatting is the last step.** cljfmt runs only on a file that was already
  clean; `--no-format` skips it, and a dirty file is left as written.
- **A refusal is a decision.** `--force` drops only the comments or `#_` the
  edit would remove; it never overrides an ambiguous address or a pair side.
- **Check after a token edit.** `form check` is the cheapest way to prove that
  a hand edit still parses and keeps pair parity.

## Locate the script

The skill directory is:

- `${CLAUDE_SKILL_DIR}` in Claude Code;
- the `Base directory for this skill:` line in OpenCode;
- the parent of the `SKILL.md` path in Pi's `location="…"`;
- otherwise the directory two levels above `scripts/form.clj`.

Call it as `bb "$SKILL_DIR/scripts/form.clj" …`, with `$SKILL_DIR` the resolved
absolute directory written literally into every command. A wrapper — an
`SKILL_DIR=` prefix on the line, or the `form()` shorthand from the Examples —
misses the pre-approved form in Claude Code. The bit is not executable and
must not be: APM hashes bytes, not modes.

## Workflow

### 1. Read and check the file

Read the file with the editor's Read tool and keep the exact text of the form
you will address. Run `form check <file>` when the file is unfamiliar or was
just edited by hand. Done when the check exits 0 or every finding is
understood.

### 2. Name the address

Pick the narrowest address that still names one form:

- `--var f` for a top-level definition or `ns`;
- `--at '(<form>)'` for an exact form copied from Read;
- `--line N` when the line holds one form and the text is hard to copy;
- `--in` to descend: a name resolves like `--var`, anything else is an address,
  and every level must match once.

Done when the address resolves to exactly one form; a `2` exit means zero or
several matches and the message lists the candidates.

### 3. Preview

Run the same command with `--dry-run` first when the payload is large or the
layout matters. It prints the same diff and writes nothing. Done when the diff
shows only the intended form.

### 4. Edit

```bash
bb "$SKILL_DIR/scripts/form.clj" replace src/app/core.clj \
  --in handler --at '(send-email (:user req) (:msg req))' \
  --with '(retry 3 %0)'
```

`replace` takes exactly one form; `%0` reinserts the anchor's text verbatim,
`%%` is a literal `%`. `insert` and `append` take one or more forms and reject
a live `%0` or `%%` token. A comment or `#_` outside the payload forms is
dropped with a warning. `remove` takes no payload. Done when the command exits
0, `matched:` names the intended form, and the diff is the intended change.

### 5. Re-check

Run `form check` again after an edit made outside the tool, and after any token
Edit. Done when it exits 0.

## Commands

| Command   | Meaning                                                       |
| --------- | ------------------------------------------------------------- |
| `check`   | parse, UTF-8, BOM, EOL, and pair parity for one or more files |
| `replace` | replace one form with one form                                |
| `insert`  | insert forms before or after the anchor, as siblings          |
| `append`  | add forms at the end of the anchor collection                 |
| `remove`  | remove the anchor, or a whole pair when the anchor is its key |

`append` extends the addressed collection, so address the vector or map you
want to grow (`--at '[a 1 b 2]'`, `--at '(:require …)'`), not its parent.

## Address and pair rules

- `--at` matches tree equality over the written form: `1`, `01`, `1N`, and
  `1.0` differ; `{:a 1 :b 2}` does not match `{:b 2 :a 1}`; `'x` is not
  `(quote x)`. Copy the whole form, including `#(...)` and reader macros.
- `#_` is skipped unless `--include-uneval` is passed.
- `--line` picks the shallowest form starting on the line, a wrapper ahead of
  its target; a tie is exit 2.
- `--var` accepts only the fixed head set (`def`, `defn`, `defn-`, `defmacro`,
  `defmulti`, `defonce`, `defprotocol`, `deftype`, `defrecord`,
  `definterface`, `definline`) and `ns`; a duplicate name is exit 2.
- In a map or a binding vector, `insert --before` anchors the key, and
  `insert --after` anchors the value; `remove` anchors the key. The wrong side
  is exit 5 with the hint naming the right one.
- An edit that increases the pair violations is exit 1 and is not written;
  pre-existing violations are warnings.

## Placeholder and guard

`replace` refuses (`5`) when a payload leaves `%0` inside a string, a comment,
or `#_`: the anchor would stop being live code. It also refuses when the anchor
contains a comment or `#_` and the payload has no live `%0`. `--force` drops
those nodes and prints one warning; it does not clear a pair-side refusal. Use
`--with -` to read a payload with quotes or backslashes from stdin.

## After the edit

- `unchanged` means the text did not change; nothing was written.
- `dry-run: not written` means the diff is the report.
- A `2` exit is an address problem; a `3` is usage; a `4` is I/O or a file
  that changed under the tool; a `5` is a refusal. Re-read the file after a `4`
  and retry.
- A missing cljfmt prints one warning and the edit still applies; a failing
  cljfmt writes nothing and names `--no-format`.

## Checklist

- The address matched exactly one form, and `matched:` shows the intended one.
- The diff touches only the intended span (or cljfmt's formatting).
- `form check` on the result exits 0, or the remaining finding predates the
  edit.
- No `--force` was used to get past an ambiguity or a pair side.
- The file kept its EOL, BOM, final newline, mode, and any symlink.

## Related skills

`clojure-style` decides whether the new form is idiomatic; `clojure-tooling`
owns cljfmt and clj-kondo configuration; `clojure-repl` reloads the edited
namespace.

## Reference map

- [form-cli.md](references/form-cli.md) — invocation, commands, one example
  per command, flags, exit codes, pipeline, output, files, cljfmt.
- [addressing.md](references/addressing.md) — `--at` matching, `--line`,
  `--var`, `--in`.
- [payloads.md](references/payloads.md) — `%0` and `%%`, what a payload
  carries, the preservation guard, `--force`.
- [pairs.md](references/pairs.md) — pair collections, sides, parity.
- [layout.md](references/layout.md) — the indent formula, placement, removal
  units.
- [workflow.md](references/workflow.md) — locating the skill, the edit loop,
  interpreting each error, `--force`, verification, project embedding.
