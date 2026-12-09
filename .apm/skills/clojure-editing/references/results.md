# Results

What a run prints and how to read a failure: output, diagnostics, exit
codes, recovery per message, the validation pipeline, file guarantees, and
cljfmt. How to build a call is in [commands.md](commands.md); addresses in
[addressing.md](addressing.md); payloads and refusals in
[payloads.md](payloads.md).

## Output

- Echo: `matched: <file>:<row>:<col> <preview>`, preview capped at 60
  characters, multiline forms collapsed to one line. `matched:` must name the
  form you meant; if it names a neighbour, the address was not exact and
  nothing was written that you did not see in the diff.
- Diff: `--- a/<path>`, `+++ b/<path>` with the path as given, three context
  lines, hunk headers. Identical text prints `unchanged` only. The printed
  diff is capped at 40 lines plus `… N more lines`.
- `--dry-run` prints the diff and `dry-run: not written`; an unchanged edit
  prints `unchanged` only.
- `clj-form check <file>...` streams `ok <file>` or `file:row:col: <message>` per
  file, then `check: <N> files, <M> findings`. It continues after a failure,
  exits 4 if any file cannot be read, else 1 for findings, else 0.

Edit diagnostics go to stderr with the `clj-form:` prefix; warnings read
`clj-form: warning: …`. `check` findings and product output go to stdout. A
message names the fix when there is one (`; hint: …`). No stack traces unless
`CLJ_FORM_DEBUG=1`, which adds the class, message, the stack, and the captured
cljfmt streams.

## Exit codes

| code | meaning               | conditions                                                                                                                                                                                                                      |
| ---- | --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 0    | ok or unchanged       | the edit applied, the text was identical, `check` found nothing, `--help`, `--version`, `--dry-run`                                                                                                                             |
| 1    | parse or validation   | the source or payload does not parse, a `replace` payload has two forms, an edit that adds a pair violation, mixed EOL without `--eol`, cljfmt failed                                                                           |
| 2    | no match or ambiguous | zero or several matches, a `--line` tie, a duplicate `--var`, a zero or several `--in` level, an empty file                                                                                                                     |
| 3    | malformed usage       | unknown flag or command, two addresses, `--in` without `--at`, a missing flag, a flag the operation does not use, an empty payload, `%0` outside `replace`, an empty address, `--line 0`, stdin on a TTY, an unsupported suffix |
| 4    | I/O                   | unreadable or unwritable target, invalid UTF-8, a file changed since read, a repointed symlink, a rename failure                                                                                                                |
| 5    | refused               | the preservation guard fires without `--force`, or a pair-position anchor is on the wrong side                                                                                                                                  |

## Recover

Read the stderr message before retrying; every code has one fix.

A `5` is a decision, not a bug ([payloads.md](payloads.md)):

- `N comments and M #_ would be dropped` — the anchor or removal unit holds
  comments or `#_` that the new text would delete. The guard reads the anchor,
  not the payload, so carrying the text in `--with` does not clear it: narrow
  the address until the comment falls outside the edited span, or keep the
  anchor with a live `%0` ([payloads.md](payloads.md)). `--force` drops them
  with one warning.
- `%0 is not live code` — the payload has `%0` only inside a string, a
  comment, or `#_`. Fix the payload; `--force` drops the anchor.
- A pair-side hint (`anchor the key`, `anchor the value`) — swap
  `--before`/`--after` or address the key; the sides are
  [pairs.md](pairs.md).

A `4` means nothing was written:

- `file changed since read; re-read and retry` — another process or a
  formatter wrote the file between the read and the rename. Re-read it,
  re-copy the address, and retry.
- `invalid UTF-8` — the file is not UTF-8; convert it deliberately.
- `target is not writable` — fix the mode first.
- `not a regular file` — address the file, not a directory or a device.

A `2` lists every match with `file:row:col` and a preview; narrow the
address ([addressing.md](addressing.md)). A `2` with no match right after a
`4` usually means the address belongs to the old text: re-read and re-copy.

## Pipeline

| #   | stage       | action                                                         |
| --- | ----------- | -------------------------------------------------------------- |
| 1   | read        | regular file, bytes, strict UTF-8 (`CodingErrorAction/REPORT`) |
| 2   | BOM         | strip `EF BB BF`, remember to restore it                       |
| 3   | EOL         | snapshot LF, CRLF, or none; a mix needs `--eol` (exit 1)       |
| 4   | parse       | all forms, plus the baseline parity for `.clj`/`.cljs`/`.cljc` |
| 5   | address     | resolve the address and every `--in` level                     |
| 6   | payload     | expand `%0`/`%%`, parse; `insert`/`append` reject both         |
| 7   | guard       | the parsed-payload preservation check                          |
| 8   | apply       | edit the text span                                             |
| 9   | re-parse    | the result must parse                                          |
| 10  | parity      | only an edit that adds a violation at a new position fails     |
| 11  | cljfmt      | only if the original was clean and `--no-format` is absent     |
| 12  | restore     | EOL, BOM, final-newline rule                                   |
| 13  | concurrency | re-stat size, mtime, file key, resolved path, link text        |
| 14  | write       | atomic move with the target's POSIX mode                       |
| 15  | report      | `matched:`, unified diff, `unchanged`, or `dry-run`            |

`check` runs steps 1-4 and reports; it never formats, edits, or writes.
`--dry-run` runs through the report and skips the write.

## Files

- Invalid UTF-8 is exit 4 with no write; a Latin-1 file must not become
  U+FFFD.
- A BOM is stripped before parsing and restored before the write.
- Mixed EOL is exit 1 unless `--eol keep-majority` or `--eol normalize`
  resolves it.
- A uniform CRLF file is converted back exactly; the final newline is
  preserved (a file without one keeps that; a file that becomes empty is 0
  bytes).
- A symlink is resolved first, so the target is written and the link stays.
- The write is atomic: a temp file in the target's directory, the target's
  POSIX mode copied, `ATOMIC_MOVE` with a `REPLACE_EXISTING` retry. Owner,
  group, ACLs, and xattrs are not copied; xattrs print one warning. Hard links
  break.
- A concurrent write is detected through size, mtime, file key, resolved
  path, and link text immediately before the rename; the edit is refused with
  exit 4 and `file changed since read; re-read and retry`.

## cljfmt

On by default; `--no-format` opts out. It runs as the last step and only on a
file that was already clean: `cljfmt check -` with the original LF text, then
`cljfmt fix -` with the edited text when the check exits 0. A dirty file is
left as written, which keeps the diff minimal and a CRLF file from looking
dirty. A missing binary prints one warning and continues. Any other check
exit, a non-zero fix, or fix output that does not parse is exit 1 with
`nothing was written` and a `--no-format` hint. cljfmt's own streams are
captured and never printed unless `CLJ_FORM_DEBUG=1`.
