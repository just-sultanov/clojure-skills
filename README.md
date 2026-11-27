# clojure-skills

[![ci](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml)
[![release](https://github.com/just-sultanov/clojure-skills/actions/workflows/release.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/release.yml)
[![license: Apache-2.0 AND CC-BY-3.0](https://img.shields.io/badge/license-Apache--2.0%20AND%20CC--BY--3.0-blue)](#sources-and-license)

Agent skills for working with Clojure.

## Why

`cljfmt` and `clj-kondo` catch mechanical formatting and lint errors. This
skill covers the rules they do not enforce and the judgement calls around
them: which form is idiomatic, how to name a var, when a macro is warranted,
what a docstring must contain, and which rule changes on a non-JVM dialect.
It turns [The Clojure Style Guide](https://guide.clojure.style) into a short
workflow, a replacement table, and topic references that an agent opens only
when it needs the rationale.

## What it does

An agent that loads the skill applies the guide's judgement calls to the code
it writes or reviews. For example, it replaces a single-branch `if` that wraps
`do` with `when`, and a manual empty check with `seq`:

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
tests, and the dialect-specific rules before returning the diff.

## Install

With [APM](https://github.com/microsoft/apm), the package manager for agent
skills, instructions and MCP servers:

```bash
apm install just-sultanov/clojure-skills#v0.2.0 --target agent-skills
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

The package ships one skill, `clojure-style`. `--skill` selects it by name,
which matters once the package grows:

```bash
apm install just-sultanov/clojure-skills#v0.2.0 --skill clojure-style --target agent-skills
```

Requires APM 0.39 or newer. Add `-g` to install for your user account
(`~/.agents/skills/`, `~/.claude/skills/`) instead of one project. The tag
pins the release; `apm.lock.yaml` records its commit.

APM is optional: the `skills` CLI and the release zip install the same files.

With the [`skills` CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add https://github.com/just-sultanov/clojure-skills/tree/v0.2.0/.apm/skills/clojure-style
```

To install by hand, copy the skill directory into the location your agent
reads. From a clone, it is `.apm/skills/clojure-style/`; from the
[latest release](https://github.com/just-sultanov/clojure-skills/releases/latest)
zip, it is `skills/clojure-style/`. Copy it to `.agents/skills/clojure-style/`,
`.claude/skills/clojure-style/`, or the equivalent directory.

The skills are plain Markdown with YAML frontmatter, so they work with Claude
Code, OpenCode, Codex, Cursor, and any other agent that reads `SKILL.md`.

## What this is not

- Not a formatter or linter: keep `cljfmt` and `clj-kondo`.
- Not the official style guide: this is a CC BY 3.0 adaptation; see
  [NOTICE](NOTICE).
- Not a guarantee: review the agent's diff before merging.

## Status

The package is 0.x: skill content can change between minor versions, so pin a
tag. It is tested with APM 0.39.0 and the `skills` CLI.

## Skills

| Skill                                                 | Use it when                                                                                                                            |
| ----------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| [`clojure-style`](.apm/skills/clojure-style/SKILL.md) | Writing, reviewing, formatting, or refactoring Clojure code in any dialect; choosing idiomatic forms; setting up cljfmt and clj-kondo. |

`clojure-style` is a condensed, agent-oriented version of
[The Clojure Style Guide](https://guide.clojure.style); the per-topic detail
lives in its [references](.apm/skills/clojure-style/references).

## Repository layout

```text
apm.yml                 APM manifest: name, version, license, dependencies
apm.lock.yaml           resolved package state (generated, committed)
NOTICE                  package attribution and the pinned guide revision
CHANGELOG.md            release notes, one section per version
.apm/
  skills/
    <skill-name>/
      SKILL.md
      NOTICE            attribution that ships with the skill
      references/
      assets/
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
mise run lint         # markdownlint, typos, and the cljfmt asset
mise run check        # all checks: format, lint, docs, APM audit and pack
mise run apm:install  # redeploy the skills into this repo
```

`mise run check` includes `apm:check`, which rewrites `apm.lock.yaml` when a
skill changed: run it before committing and stage the updated lockfile. CI
does the same, and there `CI=true` makes `apm install` refuse to rewrite a
stale lockfile, so a stale one fails the build.

`docs:check` verifies that every relative link resolves, that each `SKILL.md`
name matches its directory, that every reference appears in the reference map,
that the skill `NOTICE` carries the pinned revision, and that `CHANGELOG.md`
has a section for the version in `apm.yml`.

Git hooks are managed by [hk](https://github.com/jdx/hk); `mise run setup`
installs the hook and the toolchain. The hook runs `mise run check` before
each commit.

Editor defaults live in [.editorconfig](.editorconfig), mirroring the
`clojure-style` [tooling](.apm/skills/clojure-style/references/tooling.md)
recommendation.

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
so the bundle carries `LICENSE` and `README.md`), writes a `.sha256` sidecar,
and creates the GitHub release with the matching changelog section as its
notes.

Keep `version:` equal to the tag; consumers see it in their lockfile.

## Sources and license

The repository is licensed under the
[Apache License 2.0](LICENSE). New skills are Apache-2.0 unless their
`SKILL.md` frontmatter declares another license. Because the package ships
CC BY content, the manifest and the generated `plugin.json` declare
`Apache-2.0 AND CC-BY-3.0`.

The `clojure-style` skill is the exception: it is licensed under
[CC BY 3.0](.apm/skills/clojure-style/LICENSE) because its rules are adapted
from
[bbatsov/clojure-style-guide](https://github.com/bbatsov/clojure-style-guide)
by Bozhidar Batsov and contributors. The pinned revision, attribution, and
change summary travel with the installed skill in
[.apm/skills/clojure-style/NOTICE](.apm/skills/clojure-style/NOTICE); the
repository [NOTICE](NOTICE) holds the full change log.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the checks and the release flow,
and [AGENTS.md](AGENTS.md) for the conventions a new skill must follow. Open an
issue with the bug or rule-change template, and follow the
[Code of Conduct](CODE_OF_CONDUCT.md).

## Disclaimer

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team, Cognitect, or the editors of the style
guide. “Clojure” is used descriptively to refer to the programming language.
