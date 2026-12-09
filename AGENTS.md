# AGENTS.md

Conventions for adding or changing skills in this repository.

## Purpose

Each skill teaches an agent a repeatable Clojure workflow. A skill is not a
copy of a document and not a collection of facts: it is a short procedure plus
the reference an agent consults while running it. The package holds independent
skills; consumers select one with `--skill`.

## Layout

```text
apm.yml                  manifest: name, version, license, dependencies
apm.lock.yaml            generated package state, committed
README.md                skill catalog: one table row per skill
CHANGELOG.md             release notes, one section per version
NOTICE.md                aggregate attribution and upstream change log
.apm/skills/<skill-name>/
  SKILL.md               required
  NOTICE.md              attribution, for skills adapted from another work
  LICENSE                only when the skill has its own license
  references/*.md        topic detail, linked from SKILL.md
  scripts/*              a self-contained CLI with bb.edn and tests
  assets/*               configs or templates meant to be copied
bin/<skill-name>/        per-skill tasks, e.g. diff for an upstream pin
bin/notice/              shared NOTICE.md tasks: check, diff, test, and the
                         parser they all require
```

The directory name and the `name` in frontmatter must match. Use lowercase
letters, digits, and hyphens. Every skill also gets an entry in the README
Skills catalog.

## Licensing

The repository is Apache-2.0 (see `LICENSE`). A skill declares its license in
`SKILL.md`; without a `license:` line it is Apache-2.0. A skill that adapts
third-party text keeps the upstream license: put the license text in
`.apm/skills/<skill-name>/LICENSE` and an attribution in
`.apm/skills/<skill-name>/NOTICE.md` naming the author, source, license, pinned
revision, and changes. The attribution must ship with the skill: the
repository `NOTICE.md` is not part of the bundle, the copy inside the skill
directory is.

The manifest's `license:` is the union of the skill licenses. It is currently
`Apache-2.0 AND CC-BY-3.0 AND CC-BY-SA-4.0 AND EPL-1.0 AND EPL-2.0 AND MIT`
because `clojure-style` and the testing rules in `clojure-testing` are
CC BY 3.0, `clojure-versions`, `clojure-deps`, and `clojure-repl` are EPL 1.0,
`clojure-babashka` is EPL 1.0 and CC BY-SA 4.0, and `clojure-tooling` is
EPL 1.0 and MIT. When a skill adds a license, update
`apm.yml`, the README license section, and the README badge.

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
- A `.agents/` or `.claude/` tree deployed before later skill edits fails
  `mise run apm:install` with `no trustworthy local deployment baseline` for
  every file APM cannot reconcile. The trees are build output: remove both
  (`rm -rf .agents .claude`) and re-run `mise run apm:install`.
- Any change under `.apm/skills/` changes the lockfile hashes: run
  `mise run apm:check` and commit the regenerated `apm.lock.yaml` with the
  skill change.
- **A release needs explicit approval.** Do not run `mise run release` or
  `mise run publish`, and do not choose the version, until the user has agreed
  to the release and the version. A plan step that mentions a release is not
  approval. If a release workflow fails, stop and report; do not ship a
  follow-up release to make it green without asking.
- Releasing is `mise run release <version>`: it sets `version:` in
  `apm.yml`, updates the README install lines, regenerates the lockfile,
  runs the checks and the bench replay, commits the release files, and tags
  `v<version>` on the same commit. It refuses to run until `CHANGELOG.md` has a
  section for that version. Push with
  `mise run publish`. Never move a published tag.
- **The release workflow owns the GitHub release.** It publishes the release
  together with its zip and checksum. Do not create, edit, delete, or upload
  release assets by hand. Releases here are immutable: assets cannot be added
  after publication, and deleting a release burns its tag name for good. If the
  workflow fails, report it and wait; create any replacement release with its
  assets in one step, or as a draft.
- **The tag sits on the release commit.** Commit every change of the phase
  first; `mise run release` then writes the `release: v<version>` commit and
  that commit, as the tip, is the one tagged. Never tag a later commit, never
  append work after the release commit and re-tag, and never recreate the tag
  to absorb a follow-up fix: whatever is discovered after the release commit
  ships in the next version. The release task refuses to tag when the version
  is already set and nothing else changed, so a rerun cannot silently move a
  tag forward.

## Adding a skill

1. Create `.apm/skills/<skill-name>/SKILL.md`. The directory name and the
   frontmatter `name` must match; use lowercase letters, digits, and hyphens.
   Done when the frontmatter has a `name` and a non-empty `description` that is
   unique across the package.
2. Put per-topic detail in `references/`, one topic per file, and link every
   file from the reference map in `SKILL.md`. Done when `docs:check` reports no
   unreferenced file.
3. Add `assets/` only for files a user copies into a project, named after the
   file they produce, with the non-default keys explained in a reference.
4. A skill that ships a CLI puts it in `scripts/`: one self-contained file, no
   `:deps`, `bb.edn` with `:paths ["."]`, `clojure.test` tests next to it, and
   invocation by absolute path. APM copies the tree verbatim and hashes bytes,
   not modes, so nothing may depend on the executable bit. Repo-only fixtures
   and the runner stay in `bin/<skill-name>/`.
5. If the skill adapts third-party text, add `NOTICE.md` and, when the license
   is not Apache-2.0, `LICENSE`; see "Skills adapted from upstream".
6. Add a row to the `## Skills` table in `README.md`, linking
   `.apm/skills/<skill-name>/SKILL.md`.
7. If the skill tracks an upstream, add `bin/<skill-name>/diff` and a caller
   of `.github/workflows/sync-skill.yml` that reads the pins from the skill's
   own `NOTICE.md`.
8. Run `mise run check`; commit the regenerated `apm.lock.yaml` and a
   `CHANGELOG.md` entry for a user-visible change. A new or renamed skill also
   needs a row in the Coverage table of [bench/readme.md](bench/readme.md); the
   `bench:check` task enforces it, and only CI runs that task.

## Changelog

`CHANGELOG.md` is the source of the GitHub release notes. Between releases
entries accumulate under `## [Unreleased]`; `mise run release <version>`
renames that heading to `## [<version>] - YYYY-MM-DD` and refuses to tag when
there is neither an unreleased section nor one for the version, and the
release workflow copies its body into the release notes.

- Write for consumers: group entries under `Added`, `Changed`, and `Fixed`,
  name the skill or area, and include the install line and a Full Changelog
  link.
- A release with no user-visible change still needs a short section; say so
  instead of omitting it.
- Never rewrite a published section. Add a new version; consumers pin tags.
- `docs:check` verifies that a section exists for the version in `apm.yml`,
  and the release workflow fails when the section cannot be extracted.

## SKILL.md

Frontmatter:

```yaml
---
name: <skill-name>
description: <domain> — use when <trigger branches>.
---
```

- Add `license:` only when the skill is not Apache-2.0, and place the license
  text in `LICENSE` next to `SKILL.md`.
- The description is the only part loaded before the skill fires. Front-load
  the domain word and list the distinct branches that should trigger it.
- One trigger per branch. Write the target behaviour, not a prohibition.
- Body order: ground rules, workflow, rules that every branch needs, checklist,
  `Related skills` when the skill names another, reference map.
- Give each workflow step a completion criterion: what makes the step done.
- Keep the body under roughly 250 lines. Push per-topic detail into
  `references/` and link it from the reference map.
- A rule lives in exactly one place, body or reference. The body carries the
  stance and the rules every branch needs; a rule a reference states lives
  only there, and the workflow step links it at the point of need.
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

## Skills adapted from upstream

A `NOTICE.md` carries one block per adapted upstream:

```text
## <owner>/<repo>
- Upstream: <owner>/<repo>
- Source: <url>
- Author: <author and contributors>
- License: <SPDX id>
- Pinned revision: <40-hex sha> (<YYYY-MM-DD>)
```

- The skill's own `NOTICE.md` is the source of truth: its blocks carry the
  pins, the licenses, and a short change summary after them. One block per
  upstream; a skill that adapts two repositories has two blocks. A NOTICE.md
  requires a `license:` line in `SKILL.md`.
- Keep the root `NOTICE.md` as the aggregate change log: a `## <skill>`
  section per adapted skill, with the same fields repeated in a
  `### <owner>/<repo>` block and the prose change log below it. `docs:check`
  fails when a skill pin sits outside that skill's section, when a block lacks
  a required field or uses a non-SPDX license, or when an adapted `NOTICE.md`
  has no `license:` line.
- One parser, `bin/notice/parse.js`, serves the `notice:check`, `notice:diff`,
  and `notice:test` tasks, `docs:check`, `bin/<skill-name>/diff`, and
  `.github/workflows/sync-skill.yml`. A per-skill caller of the sync workflow
  supplies the skill name and its issue label; the diff task and the workflow
  both read `Upstream` and `Pinned revision` from every block. Adding another
  adapted skill must not change which revision an existing one compares.
- `bin/notice/parse.test.js` and the two-pin fixture under
  `bin/notice/fixtures/` run as `mise run notice:test`; extend them when the
  format changes.
- Update the affected rules, the skill `NOTICE.md` pin and date, and the root
  `NOTICE.md` change log in one commit. Infra-only upstream changes need just
  the pin bump.
- Do not add text that implies official status, endorsement, or maintenance by
  the upstream authors.

Current adaptations:

| Skill              | Upstream                                                                                                                                                                                                                           | Sync                                                                            |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- |
| `clojure-style`    | <https://guide.clojure.style> ([bbatsov/clojure-style-guide][style-guide-source])                                                                                                                                                  | `.github/workflows/clojure-style-sync.yml`, `mise run clojure-style:diff`       |
| `clojure-versions` | [clojure/clojure-site][clojure-site], [clojure/clojure][clojure-source]                                                                                                                                                            | `.github/workflows/clojure-versions-sync.yml`, `mise run clojure-versions:diff` |
| `clojure-tooling`  | [weavejester/cljfmt][cljfmt], [clj-kondo/clj-kondo][clj-kondo], [clojure-lsp/clojure-lsp][clojure-lsp]                                                                                                                             | `.github/workflows/clojure-tooling-sync.yml`, `mise run clojure-tooling:diff`   |
| `clojure-deps`     | [clojure/clojure-site][clojure-site], [clojure/tools.deps][tools-deps], [clojure/tools.build][tools-build], [clojure/clojure][clojure-source]                                                                                      | `.github/workflows/clojure-deps-sync.yml`, `mise run clojure-deps:diff`         |
| `clojure-repl`     | [clojure/clojure-site][clojure-site], [clojure/clojure][clojure-source]                                                                                                                                                            | `.github/workflows/clojure-repl-sync.yml`, `mise run clojure-repl:diff`         |
| `clojure-testing`  | [clojure/clojure][clojure-source], [bbatsov/clojure-style-guide][style-guide-source], [clojure/test.check][test-check], [cognitect-labs/test-runner][test-runner], [lambdaisland/kaocha][kaocha], [NoahTheDuke/lazytest][lazytest] | `.github/workflows/clojure-testing-sync.yml`, `mise run clojure-testing:diff`   |
| `clojure-babashka` | [babashka/babashka][babashka-source], [babashka/book][babashka-book]                                                                                                                                                               | `.github/workflows/clojure-babashka-sync.yml`, `mise run clojure-babashka:diff` |

[style-guide-source]: https://github.com/bbatsov/clojure-style-guide
[clojure-site]: https://github.com/clojure/clojure-site
[clojure-source]: https://github.com/clojure/clojure
[cljfmt]: https://github.com/weavejester/cljfmt
[clj-kondo]: https://github.com/clj-kondo/clj-kondo
[clojure-lsp]: https://github.com/clojure-lsp/clojure-lsp
[tools-deps]: https://github.com/clojure/tools.deps
[tools-build]: https://github.com/clojure/tools.build
[babashka-source]: https://github.com/babashka/babashka
[babashka-book]: https://github.com/babashka/book
[test-check]: https://github.com/clojure/test.check
[test-runner]: https://github.com/cognitect-labs/test-runner
[kaocha]: https://github.com/lambdaisland/kaocha
[lazytest]: https://github.com/NoahTheDuke/lazytest

## Before committing

- `name` matches the directory; the description is present and unique.
- `mise run check` passes, and `apm.lock.yaml` is committed with any change
  under `.apm/skills/` (the check regenerates it via `apm:check`).
- Every link in `SKILL.md` and in `references/` resolves; `docs:check` enforces
  this together with the reference map, frontmatter, README catalog, and
  `NOTICE.md` blocks.
- Every reference appears in the reference map.
- Every skill has an entry in the README Skills catalog.
- A non-Apache `license:` has a `LICENSE` next to `SKILL.md`.
- Each skill's pinned revision appears in the root `NOTICE.md`; the skill's
  own `NOTICE.md` still matches the revision the rules come from.
- The root `NOTICE.md` has a section for every adapted skill.
- No skill restates another skill's rules.
- `CHANGELOG.md` has a section for the version in `apm.yml`, with an entry for
  every user-visible change.
- `mise run bench:check` passes when a skill, a scenario, or the Coverage table
  changed; `mise run bench:test` passes when the harness, a scenario, or a
  canned run changed. Neither runs in `mise run check`, so the pre-commit hook
  does not cover them; both are in the CI `bench` job, and the release task
  runs `bench:test` before it tags.

The [hk](https://github.com/jdx/hk) pre-commit hook (see [hk.pkl](hk.pkl)) runs
`mise run check` automatically before each commit; install it with
`hk install --mise`.

## Benchmark harness

The harness (`bench/`, `bin/bench/`) measures whether a skill changes what an
agent does. It is repository-only, never packaged. Real runs need `pi`; both
real and offline runs need `jq` on the pi adapter path and `timeout`/`gtimeout`;
the offline checks also need the JDK and the Clojure CLI. Design, contracts,
and the reading guide: [bench/readme.md](bench/readme.md).
