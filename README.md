# clojure-skills

[![release](https://img.shields.io/github/v/release/just-sultanov/clojure-skills?label=release)](https://github.com/just-sultanov/clojure-skills/releases/latest)
[![ci](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml)
[![license: mixed](https://img.shields.io/badge/license-mixed-blue)](#sources-and-license)

[![clojure-skills: agent skills for working with Clojure](https://raw.githubusercontent.com/just-sultanov/clojure-skills/main/assets/banner.svg)](https://github.com/just-sultanov/clojure-skills)

Agent skills for working with Clojure.

Coding agents write plausible Clojure from generic training data: they assume
the newest release, ignore the project's test alias, use forms newer than the
project's Clojure version, and edit whole forms by hand. These eight skills
give the agent the community workflow — style, versions, deps, REPL, testing,
tooling, Babashka, and structural editing — and teach it to read the project's
own files before it answers.

Each skill is a Markdown file with YAML frontmatter. The agent sees only the
description until a task matches, then loads the body and opens the references
it needs. The skills add no MCP server or plugin runtime.

[Install](#install) · [Try it](#try-it) · [Skills](#skills) ·
[Benchmark](#benchmark) ·
[Discussions](https://github.com/just-sultanov/clojure-skills/discussions) ·
[Changelog](CHANGELOG.md)

## Try it

| Ask your agent                                             | Skill              |
| ---------------------------------------------------------- | ------------------ |
| “Review this namespace against the community style guide.” | `clojure-style`    |
| “This test fails only in CI; diagnose it.”                 | `clojure-testing`  |
| “Can I use `:keys!` here?” — on a 1.12 project             | `clojure-versions` |
| “Replace this `defn` with a retry wrapper.”                | `clojure-editing`  |

## Install

With [APM](https://github.com/microsoft/apm), the package manager for agent
skills, instructions and MCP servers:

```bash
apm install just-sultanov/clojure-skills#v0.13.0 --target agent-skills
```

`--target` is required in a project that has no harness marker yet; without
it APM stops with `No harness detected`. Target choices:

- `agent-skills` writes the shared `.agents/skills/` that Copilot, Cursor,
  Codex, OpenCode, Gemini CLI, Windsurf, and Antigravity read;
- `claude` writes `.claude/skills/`;
- any other APM target writes where that harness reads skills.

Pass a comma-separated list to install for several harnesses. `--skill`
selects one skill by name:

```bash
apm install just-sultanov/clojure-skills#v0.13.0 --skill clojure-style --target agent-skills
```

Requires APM 0.39 or newer. Add `-g` to install for your user account
(`~/.agents/skills/`, `~/.claude/skills/`) instead of one project. The tag pins
the release; `apm.lock.yaml` records its commit.

APM is optional: the `skills` CLI and the release zip install the same files.
With the [`skills` CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add just-sultanov/clojure-skills@v0.13.0
```

The CLI finds every skill in the repository. Pass `--skill <name>` to install
one:

```bash
npx skills add just-sultanov/clojure-skills@v0.13.0 --skill clojure-style
```

To install by hand, copy a skill directory into the location your agent reads.
From a clone it is `.apm/skills/<skill-name>/`; from the
[latest release](https://github.com/just-sultanov/clojure-skills/releases/latest)
zip it is `skills/<skill-name>/`. For `clojure-style`, copy it to
`.agents/skills/clojure-style/`, `.claude/skills/clojure-style/`, or the
equivalent directory.

The skills are Markdown with YAML frontmatter; `clojure-editing` also ships a
Babashka script. They work with Claude Code, OpenCode, Codex, Cursor, and any
other agent that reads `SKILL.md`.

## Skills

### Write

- [`clojure-style`](.apm/skills/clojure-style/SKILL.md) — idiomatic forms,
  layout, naming, threading, and destructuring in any Clojure dialect.
- [`clojure-editing`](.apm/skills/clojure-editing/SKILL.md) — whole-form edits
  with the bundled `clj-form` CLI; bracket repair and parse checks after a hand
  edit.

### Test and run

- [`clojure-testing`](.apm/skills/clojure-testing/SKILL.md) — `clojure.test`
  conventions, `test.check` properties, runners, selection, and failure
  diagnosis.
- [`clojure-repl`](.apm/skills/clojure-repl/SKILL.md) — start or attach to a
  REPL, reload namespaces, inspect runtime state, and debug an exception.

### Build and tool

- [`clojure-deps`](.apm/skills/clojure-deps/SKILL.md) — `deps.edn`, aliases,
  `-M`/`-X`/`-T` exec modes, classpath inspection, and `tools.build`.
- [`clojure-babashka`](.apm/skills/clojure-babashka/SKILL.md) — `bb` scripts and
  `bb.edn` tasks, built-in namespaces, pods, and packaging.
- [`clojure-tooling`](.apm/skills/clojure-tooling/SKILL.md) — cljfmt, clj-kondo,
  clojure-lsp, EditorConfig, and the format and lint steps of CI.

### Keep current

- [`clojure-versions`](.apm/skills/clojure-versions/SKILL.md) — the version
  matrix, 1.12 interop, 1.13 alpha destructuring, and upgrade planning.

Skills live in `.apm/skills/<skill-name>/` in this repository and
`skills/<skill-name>/` in a release bundle. `apm install --skill <skill-name>`
installs one; without `--skill`, APM installs every skill in the package.

## Benchmark

The benchmark harness asks two questions for each scenario: does the agent
actually load the skill during a task, and does the result change when it does?
Each task runs without the skill, with the skill installed, and with it forced
into the prompt; the harness records whether the agent opened `SKILL.md` and
scores behavior, code, the answer, and untouched files.

The current report covers seven skills: `clojure-versions`, `clojure-style`,
`clojure-tooling`, `clojure-repl`, `clojure-testing`, `clojure-deps`, and
`clojure-babashka`. It is generated from main at the harness commit shown in
the report; the install lines in the report point at the current release tag.
The tables and per-skill verdicts are in the
[live report](https://just-sultanov.github.io/clojure-skills/); the harness,
scenarios, and scoring rules are in [bench/readme.md](bench/readme.md).

## Status and scope

The package is 0.x: skill content can change between minor versions, so pin a
tag. CI checks the APM package, the editing CLI, the benchmark harness without
a model, and the `skills` CLI install path; the release workflow validates the
packed bundle and repeats the install at the tag.

Covers JVM Clojure and Babashka. `clojure-style` gives guidance for other
dialects; there is no ClojureScript build tooling or library-specific API
reference yet. `clojure-editing` needs Babashka (tested with 1.13.230) and a
POSIX filesystem for file modes, symlinks, and atomic moves; formatting uses
`cljfmt` when it is on `PATH`.

Missing an area? Open a [skill-change
issue](https://github.com/just-sultanov/clojure-skills/issues/new/choose) or
start a discussion.

## Development

Tools and tasks come from [mise](https://mise.jdx.dev):

```bash
mise run setup   # toolchain, deployed skills, pre-commit hook
mise run check   # format, lint, docs, tests, APM audit and pack
```

`mise run check` regenerates `apm.lock.yaml` when a skill changed; stage the
lockfile with the change. The repository dogfoods its own
[`clojure-tooling`](.apm/skills/clojure-tooling/SKILL.md) skill: cljfmt and
clj-kondo lint the skill sources through the configs committed in the repo
root. The checks, the skill conventions, and the release flow are documented
in [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md).

## Sources and license

The repository is licensed under the [Apache License 2.0](LICENSE). A skill
without a `license:` line in its `SKILL.md` is Apache-2.0; a skill adapted
from an upstream guide keeps that license in a `LICENSE` next to its
`SKILL.md` and an attribution in its own `NOTICE.md`, which ships with the
skill.

| Skill                                                       | License                             | Upstream                                                                                                               |
| ----------------------------------------------------------- | ----------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| [`clojure-style`](.apm/skills/clojure-style/SKILL.md)       | `CC-BY-3.0`                         | [bbatsov/clojure-style-guide](https://github.com/bbatsov/clojure-style-guide)                                          |
| [`clojure-testing`](.apm/skills/clojure-testing/SKILL.md)   | `CC-BY-3.0 AND EPL-1.0 AND EPL-2.0` | clojure.test, test.check, test-runner, kaocha, lazytest, and the style guide                                           |
| [`clojure-versions`](.apm/skills/clojure-versions/SKILL.md) | `EPL-1.0`                           | [clojure/clojure-site](https://github.com/clojure/clojure-site), [clojure/clojure](https://github.com/clojure/clojure) |
| [`clojure-tooling`](.apm/skills/clojure-tooling/SKILL.md)   | `EPL-1.0 AND MIT`                   | cljfmt, clj-kondo, and clojure-lsp                                                                                     |
| [`clojure-deps`](.apm/skills/clojure-deps/SKILL.md)         | `EPL-1.0`                           | [clojure/clojure-site](https://github.com/clojure/clojure-site), tools.deps, tools.build, and clojure/clojure          |
| [`clojure-repl`](.apm/skills/clojure-repl/SKILL.md)         | `EPL-1.0`                           | [clojure/clojure-site](https://github.com/clojure/clojure-site) and clojure/clojure                                    |
| [`clojure-editing`](.apm/skills/clojure-editing/SKILL.md)   | `Apache-2.0`                        | Original work                                                                                                          |
| [`clojure-babashka`](.apm/skills/clojure-babashka/SKILL.md) | `EPL-1.0 AND CC-BY-SA-4.0 AND MIT`  | [babashka/babashka](https://github.com/babashka/babashka) and [babashka/book](https://github.com/babashka/book)        |

The package license in [apm.yml](apm.yml) is the union of these:
`Apache-2.0 AND CC-BY-3.0 AND CC-BY-SA-4.0 AND EPL-1.0 AND EPL-2.0 AND MIT`.
Each adapted skill ships its upstream `LICENSE` and `NOTICE.md` next to its
`SKILL.md`; the aggregate change log is in [NOTICE.md](NOTICE.md).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the checks and the release flow,
and [AGENTS.md](AGENTS.md) for the conventions a new skill must follow. Open an
issue with the bug or skill-change template, and follow the
[Code of Conduct](CODE_OF_CONDUCT.md). Questions and skill requests belong in
[Discussions](https://github.com/just-sultanov/clojure-skills/discussions).

## Disclaimer

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team, Cognitect, or the maintainers of any
upstream guide. “Clojure” is used descriptively to refer to the programming
language.
