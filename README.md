# clojure-skills

[![ci](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml)
[![release](https://github.com/just-sultanov/clojure-skills/actions/workflows/release.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/release.yml)
[![license: Apache-2.0 AND CC-BY-3.0 AND EPL-1.0 AND MIT](https://img.shields.io/badge/license-Apache--2.0%20AND%20CC--BY--3.0%20AND%20EPL--1.0%20AND%20MIT-blue)](#sources-and-license)

Agent skills for working with Clojure. Each skill is a self-contained workflow
plus the topic references an agent opens only when it needs the rationale.

## Why

`cljfmt` and `clj-kondo` catch mechanical formatting and lint errors. They do
not tell an agent which form is idiomatic, what an upgrade to Clojure 1.12
changes, how to add a dependency or an alias, or how to get from `deps.edn` to
a jar. The skills here cover those judgement calls and workflows, one skill
per source of truth:

- `clojure-style` — the baseline style guide, including the rules a formatter
  cannot enforce.
- `clojure-versions` — version gates, release facts, and the upgrade
  procedure.
- `clojure-tooling` — installing and configuring the formatter, linter, and
  editor.
- `clojure-deps` — `deps.edn`, the CLI, tools, and `tools.build`.
- `clojure-repl` — starting, driving, and debugging a REPL session.
- `clojure-editing` — whole-form structural edits through the bundled `form`
  CLI: replace, insert, append, remove, and a parse/parity check.

Each skill is a short procedure, a review checklist, and topic references, so
an agent loads detail only when it needs it.

## Skills

| Skill                                                       | Use it when                                                                                                                                             |
| ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [`clojure-style`](.apm/skills/clojure-style/SKILL.md)       | Writing, reviewing, formatting, or refactoring Clojure code in any dialect; choosing idiomatic forms; applying the project's formatter and linter.      |
| [`clojure-versions`](.apm/skills/clojure-versions/SKILL.md) | A project targets 1.12+; code may use 1.13 destructuring or another version-gated form; a Clojure or JDK version bump is planned.                       |
| [`clojure-tooling`](.apm/skills/clojure-tooling/SKILL.md)   | Setting up or repairing cljfmt, clj-kondo, clojure-lsp, EditorConfig, or the format and lint steps of CI.                                               |
| [`clojure-deps`](.apm/skills/clojure-deps/SKILL.md)         | Changing `deps.edn` and the Clojure CLI; adding coordinates or aliases; choosing exec modes; inspecting the classpath; packaging jars and uberjars.     |
| [`clojure-repl`](.apm/skills/clojure-repl/SKILL.md)         | Starting or connecting `clojure.main` or a socket REPL; reloading namespaces; inspecting state; adding a library interactively; debugging an exception. |
| [`clojure-editing`](.apm/skills/clojure-editing/SKILL.md)   | Editing a whole form structurally; checking that a file parses and keeps pair parity; repairing brackets or layout after a hand edit.                   |

Skills live in `.apm/skills/<skill-name>/`. `apm install --skill <skill-name>`
installs one; without `--skill`, APM installs every skill in the package.

### clojure-style

`clojure-style` turns [The Clojure Style Guide](https://guide.clojure.style)
into a short workflow, a replacement table, and topic references. It replaces
a single-branch `if` that wraps `do` with `when`, and a manual empty check with
`seq`:

```clojure
;; before
(if (not (empty? xs))
  (do (println (first xs))
      (recur (rest xs))))

;; after
(when (seq xs)
  (println (first xs))
  (recur (rest xs)))
```

It also checks naming, docstrings, `ns` shape, threading, state, macros,
tests, and the dialect-specific rules before returning the diff. The per-topic
detail lives in its [references](.apm/skills/clojure-style/references).

### clojure-versions

`clojure-versions` records which release first has a form and what an upgrade
changes. It covers the Java interop added in 1.12, the checked destructuring
introduced in the 1.13 alphas, and the upgrade procedure itself:

```clojure
;; 1.12: a Java method as a value, no wrapper function
(mapv String/.toUpperCase ["a" "b"])  ; ["A" "B"]

;; 1.13 alpha: required keys instead of silent nil
(let [{:keys! [id]} {:id 1}] id)
```

The matrix lives in its [references](.apm/skills/clojure-versions/references);
every row names the change log entry or release post it came from.

### clojure-tooling

`clojure-tooling` installs and configures the tools the other skills assume:
cljfmt for formatting, clj-kondo for linting, clojure-lsp for the editor, and
the `.editorconfig` baseline. It fixes a project that formats differently in
the editor and in CI:

```bash
cljfmt check .                        # non-zero while findings remain
clj-kondo --lint src test             # same findings as the editor
clojure-lsp format --dry              # what the editor would change
```

The per-tool detail lives in its
[references](.apm/skills/clojure-tooling/references).

### clojure-deps

`clojure-deps` covers `deps.edn`, the Clojure CLI, tool invocation, and
`tools.build`. It resolves a version conflict, checks the resulting classpath,
and builds a jar from the same alias the build uses:

```bash
clj -Stree                             # which libs and versions were selected
clj -Spath | tr ':' '\n'               # one classpath entry per line
clj -T:build jar                       # build from build.clj
```

It also covers coordinates, alias merge rules, `-M`/`-X`/`-T`, installed
tools, `invoke-tool`, and uberjars. The per-topic detail lives in its
[references](.apm/skills/clojure-deps/references).

### clojure-repl

`clojure-repl` starts a REPL, loads the project into it, and keeps the session
honest: reload from source, inspect without guessing, add a library for one
session, and turn an exception into a reproduction:

```bash
clj -M:dev                       # REPL with the project's dev alias
clj -J-Dclojure.server.repl='{:port 5555 :accept clojure.core.server/repl}'
```

```clojure
(require 'my.app.core :reload)   ; re-read the edited file
(add-lib 'org.clojure/data.json {:mvn/version "2.5.2"})
```

It also covers `clojure.main` options, socket servers, `doc`, `dir`,
`source`, `apropos`, `tap>`, `*e`, the launcher error report, and clean
shutdown. The per-topic detail lives in its
[references](.apm/skills/clojure-repl/references).

### clojure-editing

`clojure-editing` owns whole-form edits: the agent copies a form from Read,
sends the new text, and the `form` CLI owns brackets, layout, and validity.
One command addresses exactly one form; `%0` reinserts the addressed form
verbatim, so a wrap does not retype it:

```bash
bb <skill>/scripts/form.clj replace src/app/core.clj \
  --in handler --at '(send-email (:user req) (:msg req))' \
  --with '(retry 3 %0)'
```

`check` proves a file parses and keeps pair parity after a token edit;
`insert`, `append`, and `remove` place forms by the surrounding layout, and a
preservation guard refuses any edit that would drop a comment or `#_`. The
per-branch detail lives in its
[references](.apm/skills/clojure-editing/references).

## Install

With [APM](https://github.com/microsoft/apm), the package manager for agent
skills, instructions and MCP servers:

```bash
apm install just-sultanov/clojure-skills#v0.7.0 --target agent-skills
```

`--target` is required in a project that has no harness marker yet; without
it APM stops with `No harness detected`. Target choices:

- `agent-skills` writes the shared `.agents/skills/` that Copilot, Cursor,
  Codex, OpenCode, Gemini CLI, Windsurf, and Antigravity read;
- `claude` writes `.claude/skills/`;
- any other APM target writes where that harness reads skills.

Pass a comma-separated list to install for several harnesses, or record the
choice in `apm.yml` so every install uses it:

```yaml
targets:
  - agent-skills
  - claude
```

`--skill` selects one skill by name, which matters once the package grows:

```bash
apm install just-sultanov/clojure-skills#v0.7.0 --skill clojure-style --target agent-skills
```

Requires APM 0.39 or newer. Add `-g` to install for your user account
(`~/.agents/skills/`, `~/.claude/skills/`) instead of one project. The tag
pins the release; `apm.lock.yaml` records its commit.

APM is optional: the `skills` CLI and the release zip install the same files.

With the [`skills` CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add https://github.com/just-sultanov/clojure-skills/tree/v0.7.0/.apm/skills/clojure-style
```

Replace the last path segment with another skill directory to install that
skill.

To install by hand, copy a skill directory into the location your agent reads.
From a clone it is `.apm/skills/<skill-name>/`; from the
[latest release](https://github.com/just-sultanov/clojure-skills/releases/latest)
zip it is `skills/<skill-name>/`. For `clojure-style`, copy it to
`.agents/skills/clojure-style/`, `.claude/skills/clojure-style/`, or the
equivalent directory.

The skills are plain Markdown with YAML frontmatter, so they work with Claude
Code, OpenCode, Codex, Cursor, and any other agent that reads `SKILL.md`.

## Scope

- Not a formatter or linter: keep `cljfmt` and `clj-kondo`.
- Not a substitute for project convention: a skill follows the code around it
  and names the deviation instead of reformatting it.
- Not a guarantee: review the agent's diff before merging.
- Not official: a skill adapted from an upstream guide is not endorsed by its
  authors; the skill's `NOTICE` records the source and the license.

## Status

The package is 0.x: skill content can change between minor versions, so pin a
tag. It is tested with APM 0.39.0 and the `skills` CLI.

## Repository layout

```text
apm.yml                 APM manifest: name, version, license, dependencies
apm.lock.yaml           resolved package state (generated, committed)
NOTICE                  aggregate attribution and upstream change log
CHANGELOG.md            release notes, one section per version
README.md               skill catalog and install/development guide
.apm/
  skills/
    <skill-name>/
      SKILL.md
      NOTICE            attribution that ships with the skill
      LICENSE           skill-specific license, when not Apache-2.0
      references/       one topic per file, linked from SKILL.md
      scripts/          a self-contained babashka CLI with bb.edn and tests
      assets/           configs or templates a user copies into a project
bin/                    mise tasks; shared NOTICE tasks live in bin/notice/
```

Each skill is a self-contained directory under `.apm/skills/`; more skills will
follow the same layout. APM reads that directory when a consumer installs the
package. The copies under `.agents/` and `.claude/` are generated by `mise run
apm:install` for local use and are not committed.

## Development

Tools and tasks come from [mise](https://mise.jdx.dev). Set up a fresh clone
with one command:

```bash
mise run setup   # toolchain, deployed skills, pre-commit hook
```

It installs the pinned toolchain from [mise.lock](mise.lock), deploys the
skills into `.agents/` and `.claude/`, and wires the
[hk](https://github.com/jdx/hk) pre-commit hook (configuration in
[hk.pkl](hk.pkl)), which runs `mise run check` before each commit. The task is
idempotent; run it again after pulling tool changes.

Then use the tasks directly:

```bash
mise run fmt          # format Markdown and TOML
mise run lint         # markdownlint, typos, cljfmt, clj-kondo on skill sources
mise run check        # all checks: format, lint, docs, APM audit and pack
mise run apm:install  # redeploy the skills into this repo
```

`mise run <skill>:diff` lists the upstream commits each pinned revision of
that skill is missing. The `notice:*` tasks in `bin/notice/` read every NOTICE
block through one parser: `notice:check` validates the blocks,
`notice:test` runs the parser tests and the two-pin fixture, and the sync
workflow loads the same parser.

`mise run check` includes `apm:check`, which rewrites `apm.lock.yaml` when a
skill changed: run it before committing and stage the updated lockfile. CI
does the same, and there `CI=true` makes `apm install` refuse to rewrite a
stale lockfile, so a stale one fails the build.

`docs:check` verifies that every relative link resolves, that each skill
directory has a `SKILL.md` with a matching name and a unique description, that
every reference appears in the reference map, that a non-Apache `license:` has
a `LICENSE` next to `SKILL.md`, that every skill appears in the README Skills
table, and that `CHANGELOG.md` has a section for the version in `apm.yml`. It
depends on `notice:check`, which requires a `license:` line in an adapted
skill's `SKILL.md` and one block per upstream, headed `## <owner>/<repo>` and
carrying `Upstream`, `Source`, `Author`, `License` (one SPDX id), and
`Pinned revision: <40-hex sha> (<YYYY-MM-DD>)`; each pin must appear inside
that skill's `## <skill>` section of the root [NOTICE](NOTICE), whose blocks
repeat the same fields at `###` level. It also depends on `notice:test`, which
runs the parser's unit tests and the two-pin fixture.

Git hooks are managed by [hk](https://github.com/jdx/hk); `mise run setup`
installs the hook and the toolchain. The hook runs `mise run check` before
each commit.

Editor defaults live in [.editorconfig](.editorconfig), mirroring the tooling
recommendation in the
[`clojure-tooling` references](.apm/skills/clojure-tooling/references).

The repository dogfoods its own
[`clojure-tooling`](.apm/skills/clojure-tooling/SKILL.md) skill: the root
[.cljfmt.edn](.cljfmt.edn) is the shipped asset copied in place, `mise run
lint` runs `cljfmt check` before `clj-kondo --lint` on every skill's Clojure
sources, [.clj-kondo/config.edn](.clj-kondo/config.edn) is committed while
its cache is ignored, and [.lsp/config.edn](.lsp/config.edn) points
clojure-lsp at the same config files — so the editor, the command line, and
CI lint one source.

## Releasing

A release is a git tag. Write the `## [<version>]` section in
[CHANGELOG.md](CHANGELOG.md) first, then run `mise run release <version>`. The
task sets `version:` in [apm.yml](apm.yml), updates the `apm install` and
`skills` CLI lines in the Install section, regenerates
[apm.lock.yaml](apm.lock.yaml) through `mise run check`, commits the release
files, and tags the commit `v<version>`:

```bash
mise run release 0.2.1
mise run publish
```

Pushing a `v*` tag runs the
[release workflow](.github/workflows/release.yml), which gates the version and
the clean tree, packs an Agent Plugin bundle (`apm pack --format agent-plugin`,
so the bundle carries `LICENSE` and `README.md`), checks every source skill is
in the bundle, writes a `.sha256` sidecar, and creates the GitHub release with
the matching changelog section as its notes.

Keep `version:` equal to the tag; consumers see it in their lockfile.

## Sources and license

The repository is licensed under the
[Apache License 2.0](LICENSE). Each skill's license comes from its `SKILL.md`:
a skill without a `license:` line is Apache-2.0, and the package license in
`apm.yml` is the union of them. Today that is
`Apache-2.0 AND CC-BY-3.0 AND EPL-1.0 AND MIT`, because `clojure-style` is
CC BY 3.0, `clojure-versions`, `clojure-deps`, and `clojure-repl` are adapted
from Clojure project documentation under EPL 1.0, and `clojure-tooling` is
adapted from the cljfmt, clj-kondo, and clojure-lsp documentation under
EPL 1.0 and MIT.

New skills are Apache-2.0 unless their `SKILL.md` declares another license. A
skill that adapts third-party text keeps the source license in a `LICENSE` file
next to `SKILL.md` and an attribution in its `NOTICE`; the repository `NOTICE`
holds the aggregate change log.

The `clojure-style` skill is adapted from
[bbatsov/clojure-style-guide](https://github.com/bbatsov/clojure-style-guide)
by Bozhidar Batsov and contributors, and is licensed under
[CC BY 3.0](.apm/skills/clojure-style/LICENSE). The pinned revision,
attribution, and change summary travel with the installed skill in
[.apm/skills/clojure-style/NOTICE](.apm/skills/clojure-style/NOTICE).

The `clojure-versions` skill is adapted from
[clojure/clojure-site](https://github.com/clojure/clojure-site) and
[clojure/clojure](https://github.com/clojure/clojure) by Rich Hickey, Alex
Miller, and contributors, and is licensed under
[EPL 1.0](.apm/skills/clojure-versions/LICENSE). Its pinned revisions and
change summary are in
[.apm/skills/clojure-versions/NOTICE](.apm/skills/clojure-versions/NOTICE).

The `clojure-tooling` skill is adapted from
[weavejester/cljfmt](https://github.com/weavejester/cljfmt),
[clj-kondo/clj-kondo](https://github.com/clj-kondo/clj-kondo), and
[clojure-lsp/clojure-lsp](https://github.com/clojure-lsp/clojure-lsp) by their
maintainers and contributors. Its cljfmt and clj-kondo material is EPL 1.0 and
its clojure-lsp material is MIT; both texts are in
[.apm/skills/clojure-tooling/LICENSE](.apm/skills/clojure-tooling/LICENSE).
The pinned revisions, the change summary, and the relicense of the tooling
notes moved from `clojure-style` are in
[.apm/skills/clojure-tooling/NOTICE](.apm/skills/clojure-tooling/NOTICE).

The `clojure-deps` skill is adapted from
[clojure/clojure-site](https://github.com/clojure/clojure-site),
[clojure/tools.deps](https://github.com/clojure/tools.deps),
[clojure/tools.build](https://github.com/clojure/tools.build), and
[clojure/clojure](https://github.com/clojure/clojure) by Rich Hickey, Alex
Miller, and contributors, and is licensed under
[EPL 1.0](.apm/skills/clojure-deps/LICENSE). Its pinned revisions and change
summary are in
[.apm/skills/clojure-deps/NOTICE](.apm/skills/clojure-deps/NOTICE).

The `clojure-repl` skill is adapted from
[clojure/clojure-site](https://github.com/clojure/clojure-site) and
[clojure/clojure](https://github.com/clojure/clojure) by Rich Hickey, Alex
Miller, and contributors, and is licensed under
[EPL 1.0](.apm/skills/clojure-repl/LICENSE). Its pinned revisions and change
summary are in
[.apm/skills/clojure-repl/NOTICE](.apm/skills/clojure-repl/NOTICE).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the checks and the release flow,
and [AGENTS.md](AGENTS.md) for the conventions a new skill must follow. Open an
issue with the bug or skill-change template, and follow the
[Code of Conduct](CODE_OF_CONDUCT.md).

## Disclaimer

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team, Cognitect, or the maintainers of any
upstream guide. “Clojure” is used descriptively to refer to the programming
language.
