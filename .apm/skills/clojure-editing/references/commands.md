# Commands

How to build a `form` call: invocation, dialects, the command synopsis, and
flags, with one pinned example per command. What a run prints and how to
recover is in [results.md](results.md); how an address matches in
[addressing.md](addressing.md); what a payload may carry in
[payloads.md](payloads.md); pair rules in [pairs.md](pairs.md).

## Invocation

```bash
bb "$SKILL_DIR/scripts/clj_form.clj" <command> <file> [ADDR] [flags]
```

One self-contained babashka file, no `:deps`, no network, no state. It never
writes `.cpcache` or touches `~/.m2`. POSIX only: it copies POSIX modes,
follows symlinks, and moves with `ATOMIC_MOVE`.

## Global command (optional)

[`bbin`](https://github.com/babashka/bbin) can install the script as
`clj-form` on `PATH`. It copies the file, so the installed command is a
snapshot. After upgrading the skill, rerun the same `bbin install` command;
`clj-form --version` prints the version of the installed copy. From the
resolved skill directory:

```sh
bbin install "$SKILL_DIR/scripts/clj_form.clj" --as clj-form
```

`clj-form` takes the same arguments as the `bb` invocation above. Installing
it requires `bbin`; running it requires `bb` and `~/.local/bin` on `PATH`.
Remove it with `bbin uninstall clj-form`. When it is not installed, the
absolute-path invocation always works.

The suffix selects the dialect: `.clj`, `.cljs`, and `.cljc` get `--var` and
parity; `.edn` parses and takes every operation except `--var`; any other
suffix is usage (3). `.bb` is not supported.

## Commands

```text
clj-form check   <file>...
clj-form replace <file> ADDR --with '<form>'
clj-form insert  <file> ADDR (--before|--after) --with '<form>...'
clj-form append  <file> ADDR --with '<form>...'
clj-form remove  <file> ADDR
clj-form --help
clj-form --version
```

`ADDR` is exactly one of `--at`, `--line`, and `--var`; zero or two is usage
(3). `clj-form` with no command prints the synopsis to stderr and exits 3 with
`run clj-form --help`; `clj-form --help` prints every command and flag to
stdout and exits 0.

`append` requires a collection anchor: a list, vector, set, map, or `#(...)`.
Anything else is a usage error (3).

## Flags by operation

`R` required, `A` allowed, `-` usage error (3).

| operation | ADDR | `--in` (`--at` only) | `--with`      | `--before`/`--after` | `--dry-run` | `--no-format` | `--include-uneval` | `--force` | `--eol` | `--feature` |
| --------- | ---- | -------------------- | ------------- | -------------------- | ----------- | ------------- | ------------------ | --------- | ------- | ----------- |
| `check`   | -    | -                    | -             | -                    | -           | -             | -                  | -         | A       | A           |
| `replace` | R    | A                    | R (one form)  | -                    | A           | A             | A                  | A         | A       | A           |
| `insert`  | R    | A                    | R (1+, no %0) | R (one)              | A           | A             | A                  | -         | A       | A           |
| `append`  | R    | A                    | R (1+, no %0) | -                    | A           | A             | A                  | -         | A       | A           |
| `remove`  | R    | A                    | -             | -                    | A           | A             | A                  | A         | A       | A           |

- `--in` repeats and requires `--at`; with `--line` or `--var` it is usage.
- `--with -` reads the payload from stdin; on a TTY that is usage with a hint.
  Write `--with=-1` when a payload starts with `-`.
- `%0` and `%%` are `replace` only ([payloads.md](payloads.md)).
- `--force` exists only for `replace` and `remove`; what it clears is in
  [payloads.md](payloads.md).
- `--include-uneval` lets `--at`, `--line`, and `--in` see inside `#_`; with
  `--var` it is a no-op.
- `--eol keep-majority|normalize` resolves mixed line endings before parsing.
  Without it, a mixed file is exit 1. `keep-majority` follows the dominant
  style; `normalize` writes LF.
- `--feature :clj` (or another keyword) selects the matching branch of a
  reader conditional; `.cljc` is the usual case, but the parser accepts one
  in any file. Without it, the same name in two branches is ambiguous. The
  selection scopes every address: an `--at` or
  `--line` inside an unselected branch matches nothing (exit 2), and `%0`
  still carries the whole anchor.

## Examples

The commands run from the caller's directory. Define the shorthand once per
session, with the resolved skill directory written literally, and every call
shortens to `clj-form <command> …`:

```bash
# once per session. A function, not an alias: an alias does not expand in a
# non-interactive bash, and the tool's own help calls it `clj-form` too.
# Replace the path with the resolved skill directory.
clj-form() { bb /absolute/path/to/clojure-editing/scripts/clj_form.clj "$@"; }

# parse and pair parity
clj-form check src/app.clj

# the shallowest form starting on a line, when the text is hard to copy
clj-form replace src/app.clj --line 19 --with '(other)'

# replace one exact form; %0 reinserts it verbatim
clj-form replace src/app.clj \
  --in handler --at '(send-email (:user req) (:msg req))' --with '(retry 3 %0)'

# insert a sibling after a top-level definition; --before mirrors it
clj-form insert src/app.clj --var handler --after --with '(defn health [] :ok)'

# append to the collection the address names, here a pair into a map
clj-form append src/app.clj --at '{:a 1 :b 2}' --with ':c 3'

# remove a definition by name and its blank line. If the definition has an
# end-of-line comment, the guard refuses unless you pass --force.
clj-form remove src/app.clj --var old-helper

# a payload with quotes or backslashes reads from stdin
echo '(prn "100% done")' |
  clj-form insert src/app.clj --at '(other)' --before --with -

# a form inside #_ needs --include-uneval
clj-form replace src/app.clj --at '(legacy 1)' --include-uneval --with '(modern 2)'
```

The arguments are the full invocation's: the `doc-examples` golden fixture runs
exactly these commands with `bb` and the script path prepended, so every
published example is pinned by a real run.

## Scope

No lint, rename, multi-file edit, daemon, state, content hashes, or cache. No
`wrap`, `raise`, `splice`, wildcard, `--count`, `--stdout`, `--edn`, `apply`,
`parse`, or clj-kondo verification yet. A token edit inside a form is Edit's
job, followed by `clj-form check`.
