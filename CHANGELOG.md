# Changelog

All notable changes to this package are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the package uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.2.3] - 2026-11-27

Release hygiene. No skill content changed.

### Changed

- `AGENTS.md` records the release rule: a phase's work lands first,
  `mise run release` writes the `release: v<version>` commit, and the tag sits
  on that commit. A published tag is never moved, so anything found after the
  release commit ships in a new version.
- `mise run release` refuses to tag when the chosen version is already set and
  nothing else changed, instead of tagging the current tree as-is.

### Fixed

- `v0.2.2` was tagged on its follow-up commit rather than on its `release:`
  commit; `v0.2.3` restores the pattern.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.2.3 --target agent-skills
```

**Full Changelog**: [v0.2.2...v0.2.3][0.2.2...0.2.3]

[0.2.2...0.2.3]: https://github.com/just-sultanov/clojure-skills/compare/v0.2.2...v0.2.3

## [0.2.2] - 2026-11-27

Multi-upstream NOTICE tooling. No skill rules changed.

### Added

- One `NOTICE` block per adapted upstream: a `## <owner>/<repo>` heading with
  `Upstream`, `Source`, `Author`, `License` (one SPDX id), and
  `Pinned revision: <40-hex sha> (<YYYY-MM-DD>)`.
- `bin/notice/`, one parser for those blocks plus the `notice:check`,
  `notice:diff`, and `notice:test` tasks, shared with `docs:check`, the
  per-skill diff, and the sync workflow, with unit tests and a two-pin
  fixture.
- `.github/workflows/sync-skill.yml`, a reusable check that opens one issue
  per moved upstream of a skill.
- `mise run clojure-style:diff` now reports every pinned upstream instead of
  a single repository.

### Changed

- The root `NOTICE` repeats each upstream block at `###` level inside the
  skill's `## <skill>` section, so a pin cannot drift into another skill's
  section.
- `docs:check` now depends on `notice:check`, which validates every block
  field and requires an adapted skill's `license:` to equal the licenses of
  its upstreams, and on `notice:test`.
- `clojure-style-sync.yml` is now a thin caller of the shared sync workflow.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.2.2 --target agent-skills
```

**Full Changelog**: [v0.2.1...v0.2.2][0.2.1...0.2.2]

[0.2.1...0.2.2]: https://github.com/just-sultanov/clojure-skills/compare/v0.2.1...v0.2.2

## [0.2.1] - 2026-11-27

Documentation, packaging, and CI fixes; no style rules changed.

### Added

- A "What it does" example and a "What this is not" section in the README.
- Manual installation from the release zip.
- A changelog, and release notes extracted from it by the release workflow.
- Documentation checks for links, skill frontmatter, reference coverage, the
  NOTICE pin, and version consistency.
- A smoke test for the packed release bundle.
- A code of conduct and a pull request template.

### Changed

- The `skills` CLI install pins the release tag instead of `main`.
- Clarified the reflection guidance for `clojure.string` and `clojure.math`,
  and how `clojure.data.xml` is aliased when both XML namespaces are required.
- The skill `NOTICE` now carries the pinned guide revision.

### Fixed

- The manual install path now matches the release bundle layout.
- Release notes are no longer an empty "Full Changelog".

### Install

```bash
apm install just-sultanov/clojure-skills#v0.2.1 --target agent-skills
```

Alternatively, use `npx skills add` with the tag URL from the README, or copy
`skills/clojure-style/` from the release zip.

**Full Changelog**: [v0.2.0...v0.2.1][0.2.0...0.2.1]

[0.2.0...0.2.1]: https://github.com/just-sultanov/clojure-skills/compare/v0.2.0...v0.2.1

## [0.2.0] - 2026-11-27

### Changed

- Split the skill references into single-topic files.
- Declared the mixed license and packed `LICENSE` and `README.md` into the
  bundle.
- Added `mise run setup`, the release workflow, and the upstream sync
  workflow.
- Corrected examples and avoided shadowing `clojure.core` names.
- Documented install targets and the `--skill` selection.

**Full Changelog**: [v0.1.0...v0.2.0][0.1.0...0.2.0]

[0.1.0...0.2.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.1.0...v0.2.0

## [0.1.0] - 2026-11-27

### Added

- The `clojure-style` skill: workflow, replacement table, review checklist,
  and topic references adapted from The Clojure Style Guide.
- A baseline `.cljfmt.edn` asset.
- The APM package manifest, lockfile, and attribution.
