# AGENTS.md

Conventions for adding or changing skills in this repository.

## Purpose

Each skill teaches an agent a repeatable Clojure workflow. A skill is not a
copy of a document and not a collection of facts: it is a short procedure plus
the reference an agent consults while running it.

## Layout

```text
skills/<skill-name>/
  SKILL.md          required
  references/*.md   topic detail, linked from SKILL.md
  assets/*          configs or templates meant to be copied
```

The directory name and the `name` in frontmatter must match. Use lowercase
letters, digits, and hyphens.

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

- One topic per file, named after the branch that reaches it.
- Start with the source and the scope in one sentence.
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

When syncing a new revision, update the commit and date in [NOTICE](NOTICE),
and note any rules added, removed, or changed. Do not add text that implies
official status, endorsement, or maintenance by the Clojure core team.

## Before committing

- `name` matches the directory.
- `mise run check` passes.
- Every link in `SKILL.md` resolves.
- Every reference appears in the reference map.
- No skill restates another skill's rules.
- The guide revision in `NOTICE` is still the one the rules come from.

The [hk](https://github.com/jdx/hk) pre-commit hook (see [hk.pkl](hk.pkl)) runs
`mise run check` automatically before each commit; install it with
`hk install --mise`.
