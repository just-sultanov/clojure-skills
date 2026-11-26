# clojure-skills

Agent skills for Clojure and related dialects.

## Install

With [APM](https://github.com/microsoft/apm), the package manager for agent
skills, instructions and MCP servers:

```bash
apm install just-sultanov/clojure-skills#v0.1.0
```

APM writes the skill where each harness you target reads it: `.agents/skills/`
for OpenCode, Codex, Copilot, Cursor and Gemini CLI, `.claude/skills/` for
Claude Code. The tag pins the release; `apm.lock.yaml` records its commit.

With the [`skills` CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add https://github.com/just-sultanov/clojure-skills/tree/main/.apm/skills/clojure-style
```

To install by hand, copy `.apm/skills/clojure-style/` into `.agents/skills/`,
`.claude/skills/`, or the equivalent directory for your agent.

The skills are plain Markdown with YAML frontmatter, so they work with Claude
Code, OpenCode, Codex, Cursor, and any other agent that reads `SKILL.md`.

## Skills

| Skill                                                 | Use it when                                                                                                                            |
| ----------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| [`clojure-style`](.apm/skills/clojure-style/SKILL.md) | Writing, reviewing, formatting, or refactoring Clojure code in any dialect; choosing idiomatic forms; setting up cljfmt and clj-kondo. |

`clojure-style` is a condensed, agent-oriented version of
[The Clojure Style Guide](https://guide.clojure.style). The entry point is
short; the per-topic detail lives in
[`references/`](.apm/skills/clojure-style/references):

- layout and whitespace
- namespace declarations and aliases
- naming
- function shape
- idioms, collections, interop, records, mutation, macros
- docstrings, comments, metadata
- testing
- dialects and file extensions
- cljfmt and clj-kondo

The skill recognizes `.clj`, `.cljs`, `.cljc`, `.cljx`, `.cljr`, `.bb`,
`.cljd`, `.clje`, `.jank`, `.lg`, and `.lpy`. The
[dialect reference](.apm/skills/clojure-style/references/dialects.md) maps each
extension to its runtime and marks where JVM-specific rules stop applying.

A baseline [`.cljfmt.edn`](.apm/skills/clojure-style/assets/cljfmt.edn) is
included as an asset.

## Repository layout

```text
apm.yml                 APM manifest: name, version, license, dependencies
apm.lock.yaml           resolved package state (generated, committed)
.apm/
  skills/
    clojure-style/
      SKILL.md
      references/
      assets/
```

Each skill is a self-contained directory under `.apm/skills/`; more skills will
follow the same layout. APM reads that directory when a consumer installs the
package. The copies under `.agents/skills/` and `.claude/skills/` are generated
by `mise run apm:install` for local use and are not committed.

## Development

Tools and tasks come from [mise](https://mise.jdx.dev); run `mise install`
after cloning. Tool versions are pinned in [mise.lock](mise.lock).

```bash
mise run fmt          # format Markdown, TOML, and the cljfmt asset
mise run lint         # markdownlint and typos
mise run check        # all checks: format, lint, APM audit and pack
mise run apm:install  # deploy the skills into this repo for local use
```

`mise run check` includes `apm:check`, which rewrites `apm.lock.yaml` when a
skill changed: run it before committing and stage the updated lockfile. CI
does the same, and there `CI=true` makes `apm install` refuse to rewrite a
stale lockfile, so a stale one fails the build.

Git hooks are managed by [hk](https://github.com/jdx/hk). After `mise install`,
run `hk install --mise` once to wire the pre-commit hook; it runs `mise run
check` before each commit. The hook configuration lives in
[hk.pkl](hk.pkl).

Editor defaults live in [.editorconfig](.editorconfig), mirroring the skill's
[tooling](.apm/skills/clojure-style/references/tooling.md) recommendation.

## Releasing

A release is a git tag. Bump `version:` in [apm.yml](apm.yml), run
`mise run apm:check` to regenerate [apm.lock.yaml](apm.lock.yaml), then commit
both and tag the same commit:

```bash
git tag -a v0.1.0 -m "v0.1.0"
git push --follow-tags
```

Keep `version:` equal to the tag; consumers see it in their lockfile. Update the
`apm install` line at the top of this README to the new tag.

## Sources and license

The repository is licensed under the
[Apache License 2.0](LICENSE). New skills are Apache-2.0 unless their
`SKILL.md` frontmatter declares another license.

The `clojure-style` skill is the exception: it is licensed under
[CC BY 3.0](.apm/skills/clojure-style/LICENSE) because its rules are adapted
from
[bbatsov/clojure-style-guide](https://github.com/bbatsov/clojure-style-guide)
by Bozhidar Batsov and contributors. The pinned revision and a description of
changes are in [NOTICE](NOTICE).

## Disclaimer

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team, Cognitect, or the editors of the style
guide. “Clojure” is used descriptively to refer to the programming language.

## Contributing

See [AGENTS.md](AGENTS.md) for the conventions a new skill must follow.
