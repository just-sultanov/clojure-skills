# form CLI

The command surface of the script that ships with this skill: invocation,
commands, flags, exit codes, the pipeline, output, and file handling. How an
address resolves is in [addressing.md](addressing.md); payloads and refusals
in [payloads.md](payloads.md); pair rules in [pairs.md](pairs.md); placement
in [layout.md](layout.md); the agent loop in [workflow.md](workflow.md).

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

## Examples

`$SKILL_DIR` is the resolved skill directory, exported in the same shell; the
commands run from the caller's directory. Define the shorthand once per session
and every call shortens to `form <command> …`:

```bash
# once per session. A function, not an alias: an alias does not expand in a
# non-interactive bash, and the tool's own help calls it `form` too.
form() { bb "$SKILL_DIR/scripts/form.clj" "$@"; }

# parse and pair parity
form check src/app.clj

# the shallowest form starting on a line, when the text is hard to copy
form replace src/app.clj --line 19 --with '(other)'

# replace one exact form; %0 reinserts it verbatim
form replace src/app.clj \
  --in handler --at '(send-email (:user req) (:msg req))' --with '(retry 3 %0)'

# insert a sibling after a top-level definition; --before mirrors it
form insert src/app.clj --var handler --after --with '(defn health [] :ok)'

# append to the collection the address names, here a pair into a map
form append src/app.clj --at '{:a 1 :b 2}' --with ':c 3'

# remove a definition by name, its blank line and trailing comment included
form remove src/app.clj --var old-helper

# a payload with quotes or backslashes reads from stdin
echo '(prn "100%% done")' |
  form insert src/app.clj --at '(other)' --before --with -

# a form inside #_ needs --include-uneval
form replace src/app.clj --at '(legacy 1)' --include-uneval --with '(modern 2)'
```

The arguments are the full invocation's: the `doc-examples` golden fixture runs
exactly these commands with `bb` and the script path prepended, so every
published example is pinned by a real run. In Claude Code the `allowed-tools`
pre-approval matches only the expanded `bb …` form — keep the literal call
there, or answer one permission prompt per call.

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
- `%0` and `%%` exist only in `replace`; `insert` and `append` reject either
  as a live token ([payloads.md](payloads.md)).
- `--force` exists only for `replace` and `remove`, and clears only the
  preservation half of the refusal ([payloads.md](payloads.md)).
- `--include-uneval` lets `--at` and `--line` see inside `#_`; elsewhere it is
  a no-op.

## Exit codes

| code | meaning               | conditions                                                                                                                                                                                                                      |
| ---- | --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 0    | ok or unchanged       | the edit applied, the text was identical, `check` found nothing, `--help`, `--dry-run`                                                                                                                                          |
| 1    | parse or validation   | the source or payload does not parse, a `replace` payload has two forms, an edit that adds a pair violation, mixed EOL, cljfmt failed                                                                                           |
| 2    | no match or ambiguous | zero or several matches, a `--line` tie, a duplicate `--var`, a zero or several `--in` level, an empty file                                                                                                                     |
| 3    | malformed usage       | unknown flag or command, two addresses, `--in` without `--at`, a missing flag, a flag the operation does not use, an empty payload, `%0` outside `replace`, an empty address, `--line 0`, stdin on a TTY, an unsupported suffix |
| 4    | I/O                   | unreadable or unwritable target, invalid UTF-8, a file changed since read, a repointed symlink, a rename failure                                                                                                                |
| 5    | refused               | the preservation guard fires without `--force`, or a pair-position anchor is on the wrong side                                                                                                                                  |

Every diagnostic goes to stderr with the `form:` prefix; warnings read
`form: warning: …`. Product output goes to stdout. A message names the fix
when there is one (`; hint: …`). No stack traces unless `FORM_DEBUG=1`, which
adds the class, message, the stack, and the captured cljfmt streams.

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
| 10  | parity      | only an edit that adds a violation fails                       |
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
