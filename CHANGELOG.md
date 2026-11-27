# Changelog

All notable changes to this package are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the package uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
