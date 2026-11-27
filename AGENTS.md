# AGENTS.md

Conventions for adding or changing skills in this repository.

## Purpose

Each skill teaches an agent a repeatable Clojure workflow. A skill is not a
copy of a document and not a collection of facts: it is a short procedure plus
the reference an agent consults while running it.

## Layout

```text
apm.yml                  manifest: name, version, license, dependencies
apm.lock.yaml            generated package state, committed
.apm/skills/<skill-name>/
  SKILL.md               required
  NOTICE                 attribution, for skills adapted from another work
  LICENSE                only when the skill has its own license
  references/*.md        topic detail, linked from SKILL.md
  assets/*               configs or templates meant to be copied
```

The directory name and the `name` in frontmatter must match. Use lowercase
letters, digits, and hyphens.

## Licensing

The package is Apache-2.0 (see `LICENSE`); `clojure-style` is CC BY 3.0, so
the manifest declares `Apache-2.0 AND CC-BY-3.0`. A new skill is Apache-2.0
unless its `SKILL.md` frontmatter declares another license; in that case
place the license text next to `SKILL.md` (as `clojure-style/LICENSE` does
for CC BY 3.0) and an attribution in `.apm/skills/<skill-name>/NOTICE` that
names the author, source, license, and changes. The attribution must ship
with the skill: the repository `NOTICE` is not part of the bundle, the copy
inside the skill directory is.

## APM package

The repository is an [APM](https://github.com/microsoft/apm) package; consumers
install it by tag. Keep these rules:

- Do not set `targets:` in `apm.yml`. A published package that pins targets
  limits which harnesses its consumers receive it for.
- Local runs name targets explicitly: `mise run apm:install` and
  `mise run apm:check` pass `--target agent-skills,claude`. Keep that list in
  sync with `apm.lock.yaml`; a different list makes `apm install --frozen`
  fail.
- `.agents/` and `.claude/` are build output. Edit `.apm/skills/`, re-run
  `mise run apm:install`, and never edit or commit the deployed copies.
- Any change under `.apm/skills/` changes the lockfile hashes: run
  `mise run apm:check` and commit the regenerated `apm.lock.yaml` with the
  skill change.
- Releasing is `mise run release <version>`: it sets `version:` in `apm.yml`,
  updates the README install line, regenerates the lockfile, commits the
  release files, and tags `v<version>` on the same commit. Push with
  `mise run publish`. Never move a published tag.

## SKILL.md

Frontmatter:

```yaml
---
name: clojure-style
description: Clojure style and idiom checks — use when writing, reviewing, formatting, or refactoring Clojure code in any dialect (.clj, .cljs, .cljc, .cljx, .cljr, .bb, .cljd, .clje, .jank, .lg, .lpy), choosing between idiomatic forms, or configuring cljfmt and clj-kondo.
---
```

- The description is the only part loaded before the skill fires. Front-load
  the domain word and list the distinct branches that should trigger it.
- One trigger per branch. Write the target behaviour, not a prohibition.
- Body order: ground rules, workflow, rules that every branch needs, checklist,
  reference map.
- Give each workflow step a completion criterion: what makes the step done.
- Keep the body under roughly 250 lines. Push per-topic detail into
  `references/` and link it from the reference map.
- Write in English, imperative, for an agent executing the skill.

## References

- One topic per file, named after the branch that reaches it. Split when a
  file covers more than one branch or passes roughly 150 lines; a focused
  file is easier for an agent to load than a long one.
- Start with the scope in one sentence. Do not repeat the guide URL; it lives
  in `SKILL.md` only.
- Rules first, then a short example. Do not paste whole source sections.
- Keep every rule in exactly one file. Link instead of repeating.
- Mark host-specific rules as such; do not present JVM interop as universal.
- Reference files may be longer than `SKILL.md`, but split by branch once a
  file passes roughly 250 lines.

## Assets

Include an asset only when an agent or user would copy it into a project.
Name it after the file it produces (`cljfmt.edn`), and explain the non-default
keys in the matching reference.

## Provenance

Rules adapted from The Clojure Style Guide must stay attributable:

- Source: <https://github.com/bbatsov/clojure-style-guide>
- Canonical: <https://guide.clojure.style>
- License: CC BY 3.0

The repository `NOTICE` holds the pinned revision and the change log; the
skill's own `.apm/skills/clojure-style/NOTICE` carries the attribution that
travels with installed copies. Update both when the source or the adaptation
changes.

The [clojure-style-sync workflow](.github/workflows/clojure-style-sync.yml)
runs monthly and opens a `clojure-style-sync` issue when the guide moves past
the pinned revision in [NOTICE](NOTICE); `mise run clojure-style:diff` shows
the same drift locally. When applying a sync: update the affected rules, bump
the pinned commit and date in NOTICE, and note rules added, removed, or
changed. Infra-only upstream changes (site, CI) need just the pin bump. Do not
add text that implies official status, endorsement, or maintenance by the
Clojure core team.

## Before committing

- `name` matches the directory.
- `mise run check` passes, and `apm.lock.yaml` is committed with any change
  under `.apm/skills/` (the check regenerates it via `apm:check`).
- Every link in `SKILL.md` and in `references/` resolves.
- Every reference appears in the reference map.
- No skill restates another skill's rules.
- The guide revision in `NOTICE` is still the one the rules come from, and
  `.apm/skills/clojure-style/NOTICE` still matches it.

The [hk](https://github.com/jdx/hk) pre-commit hook (see [hk.pkl](hk.pkl)) runs
`mise run check` automatically before each commit; install it with
`hk install --mise`.
