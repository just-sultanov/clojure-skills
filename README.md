# clojure-skills

Agent skills for Clojure and related dialects.

## Install

```bash
npx skills add just-sultanov/clojure-skills
```

Pick `clojure-style`, then the agents you use. To install without the CLI, copy
`skills/clojure-style/` into `.agents/skills/`, `.claude/skills/`, or the
equivalent directory for your agent.

The skills are plain Markdown with YAML frontmatter, so they work with Claude
Code, OpenCode, Codex, Cursor, and the other agents supported by the
[`skills` CLI](https://github.com/vercel-labs/skills).

## Skills

| Skill                                            | Use it when                                                                                                                            |
| ------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------- |
| [`clojure-style`](skills/clojure-style/SKILL.md) | Writing, reviewing, formatting, or refactoring Clojure code in any dialect; choosing idiomatic forms; setting up cljfmt and clj-kondo. |

`clojure-style` is a condensed, agent-oriented version of
[The Clojure Style Guide](https://guide.clojure.style). The entry point is
short; the per-topic detail lives in
[`references/`](skills/clojure-style/references):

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
[dialect reference](skills/clojure-style/references/dialects.md) maps each
extension to its runtime and marks where JVM-specific rules stop applying.

A baseline [`.cljfmt.edn`](skills/clojure-style/assets/cljfmt.edn) is included
as an asset.

## Repository layout

```text
skills/
  clojure-style/
    SKILL.md
    references/
    assets/
```

Each skill is a self-contained directory. More skills will follow the same
layout.

## Development

Tools and tasks come from [mise](https://mise.jdx.dev); run `mise install`
after cloning. Tool versions are pinned in [mise.lock](mise.lock).

```bash
mise run fmt     # format Markdown, TOML, and the cljfmt asset
mise run lint    # markdownlint and typos
mise run check   # verify without writing anything
```

Git hooks are managed by [hk](https://github.com/jdx/hk). After `mise install`,
run `hk install --mise` once to wire the pre-commit hook; it runs `mise run
check` before each commit. The hook configuration lives in
[hk.pkl](hk.pkl).

Editor defaults live in [.editorconfig](.editorconfig), mirroring the skill's
[tooling](skills/clojure-style/references/tooling.md) recommendation.

## Sources and license

The style rules are adapted from
[bbatsov/clojure-style-guide](https://github.com/bbatsov/clojure-style-guide)
by Bozhidar Batsov and contributors, licensed under
[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). The pinned revision
and a description of changes are in [NOTICE](NOTICE).

This repository is licensed under CC BY 3.0; see [LICENSE](LICENSE).

## Disclaimer

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team, Cognitect, or the editors of the style
guide. “Clojure” is used descriptively to refer to the programming language.

## Contributing

See [AGENTS.md](AGENTS.md) for the conventions a new skill must follow.
