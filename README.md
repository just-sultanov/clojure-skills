# clojure-skills

[![ci](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/ci.yml)
[![release](https://github.com/just-sultanov/clojure-skills/actions/workflows/release.yml/badge.svg)](https://github.com/just-sultanov/clojure-skills/actions/workflows/release.yml)
[![license: Apache-2.0 AND CC-BY-3.0 AND CC-BY-SA-4.0 AND EPL-1.0 AND MIT](https://img.shields.io/badge/license-Apache--2.0%20AND%20CC--BY--3.0%20AND%20CC--BY--SA--4.0%20AND%20EPL--1.0%20AND%20MIT-blue)](#sources-and-license)

Agent skills for working with Clojure. Each skill is a self-contained workflow
plus the topic references an agent opens only when it needs the rationale.

## Why

`cljfmt` and `clj-kondo` catch mechanical formatting and lint errors. They do
not tell an agent which form is idiomatic, what an upgrade to Clojure 1.12
changes, how to add a dependency or an alias, how to get from `deps.edn` to a
jar, or which Babashka built-in replaces a dependency. The skills here cover
those judgement calls and workflows, one skill per source of truth.

## Skills

| Skill                                                       | Use it when                                                                                                                                             |
| ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [`clojure-style`](.apm/skills/clojure-style/SKILL.md)       | Writing, reviewing, formatting, or refactoring Clojure code in any dialect; choosing idiomatic forms; applying the project's formatter and linter.      |
| [`clojure-versions`](.apm/skills/clojure-versions/SKILL.md) | A project targets 1.12+; code may use 1.13 destructuring or another version-gated form; a Clojure or JDK version bump is planned.                       |
| [`clojure-tooling`](.apm/skills/clojure-tooling/SKILL.md)   | Setting up or repairing cljfmt, clj-kondo, clojure-lsp, EditorConfig, or the format and lint steps of CI.                                               |
| [`clojure-deps`](.apm/skills/clojure-deps/SKILL.md)         | Changing `deps.edn` and the Clojure CLI; adding coordinates or aliases; choosing exec modes; inspecting the classpath; packaging jars and uberjars.     |
| [`clojure-repl`](.apm/skills/clojure-repl/SKILL.md)         | Starting or connecting `clojure.main` or a socket REPL; reloading namespaces; inspecting state; adding a library interactively; debugging an exception. |
| [`clojure-editing`](.apm/skills/clojure-editing/SKILL.md)   | Editing a whole form structurally; checking that a file parses and keeps pair parity; repairing brackets or layout after a hand edit.                   |
| [`clojure-babashka`](.apm/skills/clojure-babashka/SKILL.md) | Writing a `bb` script or `bb.edn` task; choosing Babashka over the JVM; using a built-in namespace or pod; packaging with `uberscript` or `uberjar`.    |

Skills live in `.apm/skills/<skill-name>/`. `apm install --skill <skill-name>`
installs one; without `--skill`, APM installs every skill in the package.

## Examples

`clojure-style` replaces a manual empty check with nil punning:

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

`clojure-versions` records which release first has a form, so an agent does
not propose a 1.13 alpha to a 1.12 project:

```clojure
;; 1.12: a Java method as a value, no wrapper function
(mapv String/.toUpperCase ["a" "b"])  ; ["A" "B"]

;; 1.13 alpha: required keys instead of silent nil
(let [{:keys! [id]} {:id 1}] id)
```

`clojure-editing` owns whole-form edits through the bundled `form` CLI: the
agent sends the text of one form, the tool owns brackets, layout, and
validity:

```bash
bb <skill>/scripts/form.clj replace src/app/core.clj \
  --in handler --at '(send-email (:user req) (:msg req))' \
  --with '(retry 3 %0)'
```

`form` is one Babashka script, so `clojure-editing` needs `bb` on `PATH` and a
POSIX filesystem for file modes, symlinks, and `ATOMIC_MOVE`. Formatting uses
`cljfmt` when it is on `PATH` and is skipped with a warning otherwise;
`--no-format` skips it explicitly. It does not edit `.bb` sources.

## Install

With [APM](https://github.com/microsoft/apm), the package manager for agent
skills, instructions and MCP servers:

```bash
apm install just-sultanov/clojure-skills#v0.9.0 --target agent-skills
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
apm install just-sultanov/clojure-skills#v0.9.0 --skill clojure-style --target agent-skills
```

Requires APM 0.39 or newer. Add `-g` to install for your user account
(`~/.agents/skills/`, `~/.claude/skills/`) instead of one project. The tag pins
the release; `apm.lock.yaml` records its commit.

APM is optional: the `skills` CLI and the release zip install the same files.
With the [`skills` CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add https://github.com/just-sultanov/clojure-skills/tree/v0.9.0/.apm/skills/clojure-style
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
  authors; the skill's `NOTICE.md` records the source and the license.

## Status

The package is 0.x: skill content can change between minor versions, so pin a
tag. It is tested with APM 0.39 and the `skills` CLI.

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

The package license in [apm.yml](apm.yml) is the union of the skill licenses —
today `Apache-2.0 AND CC-BY-3.0 AND CC-BY-SA-4.0 AND EPL-1.0 AND MIT`, because
six of the seven skills adapt upstream documentation and keep its license. The
per-skill map, the attribution, and the upstream change log are in
[NOTICE.md](NOTICE.md).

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
