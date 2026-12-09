# Changelog

All notable changes to this package are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the package uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.13.3] - 2026-12-09

### Fixed

- `clojure-editing`: `--in <name>` can now scope an edit to a var under a
  `#_` in a top-level scope when `--include-uneval` is passed — a top-level
  `#_`, a `#_` inside a top-level `#?` branch, or nested `#_`/`#?` — matching
  what `references/commands.md` already promised and what `--at` already did.
  `--var` stays a no-op with the flag.
- `clojure-editing`: a `--in <name>` that matches only inside `#_` now ends
  with the `--include-uneval` hint instead of a bare "matched nothing".

### Changed

- `clojure-editing`: the duplicate-`--var` hint is derived from the copies,
  not the file extension: `--feature` only when they sit in different
  reader-conditional branches, `--line <row>` when they start on different
  rows, and `--at` otherwise. A plain `.cljc` duplicate no longer gets the
  useless `--feature` advice. An ambiguous root-level `--in` name points at
  `--at`, and a live copy paired with a `#_` copy says to drop
  `--include-uneval`.

## [0.13.2] - 2026-12-09

### Fixed

- `clojure-editing`: `replace --feature :x` on a `.cljc` no longer writes the
  form with the unselected reader-conditional branches removed. `%0` expands to
  the anchor's text as the file holds it, which is what `references/payloads.md`
  already promised, so the no-op `replace --with '%0'` probe prints `unchanged`
  again instead of rewriting the file.
- `clojure-editing`: the exit-5 recovery text in `references/results.md` told
  the agent to move a comment into the payload, which cannot clear the guard
  because the guard reads the anchor. It now names the two routes that work: a
  narrower address, or a live `%0`. `references/payloads.md` separates the
  payload-drop warning from the guard.

### Changed

- `clojure-editing`: `--var` on a duplicated name now ends with a hint —
  `--feature` for a `.cljc` reader-conditional branch, `--line <row>` for a
  repeated definition. The references also state that an `ns` form is addressed
  as `--var ns` rather than by its namespace symbol, that `--feature` hides the
  unselected branches from `--at` and `--line`, that a `:require` group is a
  list of libspec forms, that `--at` ignores whitespace and line breaks, and
  that `replace` writes the payload's own indentation.

## [0.13.1] - 2026-12-09

### Changed

- `clojure-editing`: the bundled CLI is named `clj-form` throughout — the
  script is `scripts/clj_form.clj` (Clojure's underscore filename for the
  `clj-form` namespace), the help and diagnostics read `clj-form:`, the
  examples call `clj-form`, and the `bbin` line keeps `--as clj-form` because
  the file basename is `clj_form`. The `FORM_LOG`, `FORM_DEBUG`, and
  fixture-hook variables are now `CLJ_FORM_*`.

Install: `apm install just-sultanov/clojure-skills#v0.13.1 --target agent-skills`

**Full Changelog**: [v0.13.0...v0.13.1](https://github.com/just-sultanov/clojure-skills/compare/v0.13.0...v0.13.1)

## [0.13.0] - 2026-12-09

### Added

- `clojure-editing`: `form --version` prints the CLI version, and
  `references/commands.md` documents an optional global `clj-form` command
  installed from the current skill with `bbin`, including reinstalling it
  after a skill upgrade.

## [0.12.3] - 2026-12-09

### Changed

- README: install with `npx skills add just-sultanov/clojure-skills@v0.12.3`.
  The `skills` CLI already finds every skill in the repository, so the deep
  `.apm/skills/<name>` tree URL is gone. `bin/release`, `bin/docs/check`,
  `bin/skills/smoke`, and the CI and release workflows use the same source
  form.

### Fixed

- `clojure-editing`: declare `license: Apache-2.0` and a `compatibility` line
  for the Babashka and POSIX requirements. The skill now states that Babashka
  itself runs on Windows, but the bundled `form` CLI relies on POSIX file
  modes and symlinks, so Windows is not supported.
- `clojure-babashka`: declare the `bb` runtime requirement in `compatibility`.
- `clojure-versions`: name `changes.md` as the upstream Clojure change log at
  the revision pinned in `NOTICE.md`, so the agent does not look for a local
  file.

Install: `apm install just-sultanov/clojure-skills#v0.12.3 --target agent-skills`

**Full Changelog**: [v0.12.2...v0.12.3](https://github.com/just-sultanov/clojure-skills/compare/v0.12.2...v0.12.3)

## [0.12.2] - 2026-12-07

### Fixed

- Release workflow: restore the `~/.m2` cache before `bench:test`, as the CI
  bench job does. On a cold runner the Clojure CLI prints `Downloading:` lines
  into the recorded behavior output, so the canned bench replay failed and no
  release was published.

## [0.12.1] - 2026-12-07

### Added

- Benchmark trigger probes for the remaining skills: `clojure-tooling`
  (`ci-lint-version`), `clojure-repl` (`reload-running-process`),
  `clojure-testing` (`focus-one-test`, `empty-selection`), `clojure-deps`
  (`build-namespace-path`), and `clojure-babashka` (`builtin-fetch`). Each
  case asks for the concrete fix a symptom needs and scores the skill trigger
  and the answer; the Coverage table now names a scenario for every skill
  except `clojure-editing`, which keeps its own test suite.
- `clojure-testing`: the body and runner references now state that an empty
  test selection is not a pass — a selector that matches no tests can still
  exit 0. The new `empty-selection` benchmark asks for the test count and
  exit code of a known var and a typo, and requires the answer to call the
  empty run a failure.

### Changed

- `clojure-versions`: the skill now follows Clojure 1.13.0-alpha12. The core
  additions reference covers the new `assoc-some` and `regex?`, and the version
  matrix records the widened `subs` (`CharSequence`), `clojure.java.io`
  (`java.nio.file.Path`), and `vector-of` (`reduce-kv`) support. Both upstream
  pins moved to 2026-12-04.
- Benchmark scoring: a string passed to `read-string` or `load-string` is
  treated as code, and the `gate-config` answer check accepts the project's
  version instead of requiring 1.13. Both were false negatives found by the
  r10 samples.
- Benchmark answer gates: `empty-selection` accepts table test counts and
  "false positive"/"selects nothing"/"zero assertions" wording;
  `ci-lint-version` accepts a workflow version bump without repeating
  `clj-kondo`. Both were false negatives found by the first final matrix and
  fixed before the v2 run.
- Benchmark report: the `gate-config` task page shows the same prompt on
  1.11/1.12 and 1.13.0-alpha11 with the reference snippet for each, and the
  Method section states that every ratio carries its `n`, 3-run cells are
  samples, `passed when read` is an association, and the with-prompt arm is
  the body evidence.
- Benchmark report: the overview and Method section state the harness commit,
  date, concurrency, and sampling; the published report is the final v2
  matrix.
- `clojure-testing` and `clojure-tooling`: the descriptions now name the
  concrete symptom the trigger probes exercise — a slow full suite that needs
  one test or namespace selected (`kaocha --focus`, `test-runner -v/-n`,
  `lazytest -v`), a green run that selected no tests (a misspelled var or an
  empty focus selector), and a pinned linter that rejects a form the compiler
  accepts (`:keys!`, `:req!`). On r10 trigger samples, deepseek moved from 1/3
  to 10/10 for tooling; the new `empty-selection` case loads 9/10, while the
  familiar `focus-one-test` loads 6/10 and its unloaded answers are correct (a
  written exception). Qwen is 10/10 on both testing cases.
- `clojure-versions`: the skill description now also triggers on a review of
  code or a compile error for a form or destructuring key the project's
  version does not recognize, and names `:keys!`/`:req!` as the concrete
  symptoms. The `review-trap` benchmark found the older wording loaded in 1/3
  deepseek runs; the misses called `:keys!` invalid syntax instead of a 1.13
  alpha gate. The review step now states that a review reports the gate and
  the fix without editing the file.

### Fixed

- Benchmark scenario `clojure-versions/review-trap`: the answer check now
  requires `1.13`. The old `alpha` alternative matched
  `clojure.core.specs.alpha` inside the quoted macroexpansion error, so a
  review that called `:keys!` invalid syntax passed the gate check. The
  recorded deepseek runs passed 3/3 on that artifact and are stale until the
  case is rerun.

## [0.12.0] - 2026-12-02

### Added

- Benchmark harness: `bench:run --case NAME` (repeatable or comma-separated)
  narrows the matrix to the named cases, so filtering by skill no longer drags
  in every case of that skill. `bench:run --rerun` writes into an existing
  results directory instead of replacing it: the selected cells are replaced
  whole, every other run stays byte-identical, and `meta.json` keeps the
  original experiment fields while appending a `:reruns` record with the
  selector, cells, harness revision, and fixture hashes. A rerun refuses a
  target without `meta.json`, a cell absent from the stored matrix, changed run
  numbers or temperature, a different model/agent/label/sampling/concurrency,
  or a changed fixture. Reports disclose reruns with a Method caveat and an
  `includes reruns` task badge. A partial rerun is a new sample, not a
  replacement for the one-attempt fairness rule.
- Benchmark reports: a per-skill verdict (never loads, body gap, no measured
  effect, works when loaded) derived from the counts; a per-check pass table
  by arm; a gate-by-version table with the illegal-use count; the effect in
  percentage points; a diff summary in every run-ledger row. A verdict from
  fewer than three attempts per compared arm is marked provisional.
  `bench:report --public DIR` writes a publication-safe tree — counts,
  verdicts, check tables, and fixture diffs, with no answer text, transcripts,
  event logs, score files, or run links — and `bench:publish` writes it to
  `docs/`, which `.github/workflows/pages.yml` deploys to GitHub Pages. The
  README links the public report; the canned golden gains `_public/`.
- Repository tooling, not shipped in the package: a benchmark harness
  (`bench:run`, `bench:report`, `bench:check`, `bench:test`, `bench:doctor`)
  that measures whether a skill changes what an agent does. It runs each
  scenario with and without the skill on real Clojure versions, scores
  behavior, gated code forms, answers, and untouched files, and writes a
  self-contained HTML report grouped by skill and task: the per-run read state,
  per-check claim pass, and the full run ledger with each run's diff, plus a compact
  `index.md` for a PR or release note. `bench:run --out` keeps one results
  directory per model and `bench:report` combines them into a shared report
  root; `--merge` (on `bench:run` with `--out`, or on `bench:report`) writes
  `index.html` and `index.md` with one page per skill, one page per task, and
  keeps every per-model report. A built-in Markdown renderer escapes model
  output, drops raw HTML and script-capable links, and needs no pandoc or CDN.
  Every report links its skill and scenario sources, run artifacts, and
  sibling reports with relative paths. `--concurrency N` runs N sessions at
  once and records N in `meta.json`. Ships the `pi` adapter with skill
  isolation, a `replay` adapter for CI, and the first scenarios
  (`clojure-versions` `gate-config` and `review-trap`, `clojure-style`
  `rewrite-antipatterns`). CI validates
  the scenarios and replays the canned runs through the real scorer without a
  model; design and contracts in [bench/readme.md](bench/readme.md).

### Changed

- Benchmark scenario `clojure-versions/gate-config`: raises the per-run budget
  from 200 to 300 seconds. The 200-second budget censored no-skill runs while
  they were still investigating the version gate; the scenario readme now
  states the budget, and the other cases keep 200 seconds.
- Benchmark harness: `bench:run --label NAME` records an explicit report name
  in `meta.json`; reports show it as written (`local/qwen3.8-27b`,
  `openrouter/deepseek-v4.1-flash-1017`) while the results directory keeps its
  slug. Without a label, reports keep using the model string.
- Benchmark reports: the skill page is now a compact index of task cards, and
  every task has its own page with the prompt, checks, per-model and
  per-version counts, gate/check tables, and the full ledger. Every displayed
  ratio names its denominator (`27/30 runs`), so a run count cannot be mistaken
  for a task count; the overview finding, arm bars, discovery panel, skill
  cards, and model table use the same unit. The finding is a three-line read
  (without the skill, with it, the difference), the paired "matched cells"
  prose is gone, and `index.md` keeps only the finding, skill verdicts, and one
  summary table per task with links to the HTML pages; the detailed evidence
  no longer grows the Markdown summary.
- Benchmark reports: a visual de-noising pass over the generated pages and
  `index.md`. The overview separates the two metric families it mixed: "pass
  rate by arm" now shows exactly the three conditions (no skill, with skill,
  with prompt), and the auto-load rate moved to its own "skill discovery"
  panel with the passed-when-read split; the finding states the with-skill
  versus no-skill contrast. The "Skills at a glance" cards follow the same
  split — verdict, the discovery rate with its bar, and the three arms in one
  row — dropping the per-model footnote and the duplicate `loads` badge. The
  KPI card row is gone; the skill page leads
  with the verdict panel, drops the note and the per-task diagnosis prose
  that restated the tables, and drops the per-task privacy footnote in favor
  of one line in the page footer; the ledger help appears once per page, the
  `completed` outcome label is gone (the verdict chip already says it), and
  the smallest type sizes were raised to a readable floor. Every by-model
  matrix gains a "with skill passed" column and one column order everywhere;
  the gate table merges used and below-gate counts into one self-describing
  cell per arm and drops all-zero rows; Markdown blocks are joined with
  single blank lines.
- Benchmark reports: a task page leads with a readable claim and reading.
  Every summary table gains `With skill passed`. A loaded-only column appears
  only when some completed with-skill run missed the skill. The gate table says
  `below gate` with a one-line legend, the skill page header yields its
  verdict and discovery badges to one verdict panel that no longer repeats
  the table counts, and sidebar ledger filters collapse behind a summary.
- Benchmark harness: `:reading` is now required in `case.edn`; the canned
  golden keeps `index.md` exact and stores each HTML page as a normalized
  structure, so CSS and class changes do not churn it; `pi` is pinned in
  `mise.toml`; single-model report filters use the model label; and Markdown
  tables and links handle escaped pipes and nested parentheses.
- Benchmark harness: report pages are rendered with `hiccup2.core` instead of
  hand-built strings, so text is escaped by construction; the table scroll
  wrappers also close correctly now, keeping the following notes out of the
  overflow container.

### Fixed

- `clojure-versions`: the serialization reference now follows Clojure 1.12.8,
  which replaces the 1.12.7 default. Function serialization is always allowed;
  `*deserialize-code*` / `clojure.deserialize.code` gate deserialization
  (default `false`), and the removed `clojure.serializable.fns` property is no
  longer taught. The 1.12.8 release also enters the version matrix and the
  migration examples; `clojure-repl` points at the updated rules.

## [0.11.0] - 2026-12-01

A launch polish release: a first-run README, a verified release bundle, and
honest prerequisites.

### Added

- README: a concrete hook, four "Try it" prompts, a Skills catalog grouped by
  workflow, explicit scope and limits, and per-skill license and upstream rows.
- `skills:smoke`, a temp-directory install through the `skills` CLI; CI runs it
  on every push and the release workflow repeats it at the tag.
- `apm:bundle`, which rewrites the bundled README for the `skills/` layout,
  points repository-only files at the tag, and fails on a missing relative
  link.
- A README banner and a 1280x640 social preview, a release badge, and links to
  Discussions and the changelog.
- `CONTRIBUTING.md`: a "Test a skill" recipe for recording before/after agent
  behavior.

### Changed

- `clojure-editing` now states its requirements: Babashka, a POSIX filesystem,
  optional `cljfmt`, and the Claude Code-only command pre-approval.
- `clojure-versions`, `clojure-style`, and the README call 1.13 destructuring
  what it is: an alpha.
- The README install and status sections separate the APM, `skills` CLI, and
  manual paths; CI now covers the APM bundle, the editing CLI, and the
  `skills` CLI install path.

### Fixed

- The release bundle's README no longer links to `.apm/skills/`, `AGENTS.md`,
  `apm.yml`, `NOTICE.md`, `CONTRIBUTING.md`, or `CODE_OF_CONDUCT.md` paths
  that do not exist in the zip.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.11.0 --target agent-skills
```

**Full Changelog**: [v0.10.1...v0.11.0][0.10.1...0.11.0]

[0.10.1...0.11.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.10.1...v0.11.0

## [0.10.1] - 2026-12-01

A heading fix that completes the pack's shared body shape.

### Changed

- `clojure-style`: the checklist heading is `## Checklist`, like every other
  skill; `## Review checklist` was the last outlier in the shared shape.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.10.1 --target agent-skills
```

**Full Changelog**: [v0.10.0...v0.10.1][0.10.0...0.10.1]

[0.10.0...0.10.1]: https://github.com/just-sultanov/clojure-skills/compare/v0.10.0...v0.10.1

## [0.10.0] - 2026-12-01

A new testing skill that consolidates the testing topic from three other
skills.

### Added

- `clojure-testing`: writing and running tests — `clojure.test` conventions
  and fixtures, `test.check` properties, the cognitect test-runner, kaocha,
  and lazytest, a per-scope selection table (one var, one namespace,
  metadata), and failure diagnosis. Adapted from the `clojure.test`
  sources, `clojure/test.check`, `cognitect-labs/test-runner`,
  `lambdaisland/kaocha`, `NoahTheDuke/lazytest`, and the style guide's
  testing rules; the package license adds EPL-2.0 for the test-runner.

### Changed

- `clojure-style`: the Testing rules moved to `clojure-testing`; the
  reference file and its map row are gone, and Related skills points at
  the new home.
- `clojure-babashka`: the testing reference keeps only the `bb` specifics —
  the test task, exit codes, and the built-in `clojure.test.check` gates;
  assertions, fixtures, and property rules link to `clojure-testing`.
- `clojure-deps`, `clojure-repl`: Related skills point test work at
  `clojure-testing`.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.10.0 --target agent-skills
```

**Full Changelog**: [v0.9.3...v0.10.0][0.9.3...0.10.0]

[0.9.3...0.10.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.9.3...v0.10.0

## [0.9.3] - 2026-12-01

A wording fix to the style trigger.

### Changed

- `clojure-style`: the description no longer argues with `cljfmt` and
  `clj-kondo`; it names the task — idiomatic forms, layout, naming, threading,
  and destructuring. Tool setup stays with `clojure-tooling`.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.9.3 --target agent-skills
```

**Full Changelog**: [v0.9.2...v0.9.3][0.9.2...0.9.3]

[0.9.2...0.9.3]: https://github.com/just-sultanov/clojure-skills/compare/v0.9.2...v0.9.3

## [0.9.2] - 2026-12-01

A documentation-only patch that improves when each skill activates.

### Changed

- Skill descriptions now name the task or symptom a user brings — `unbalanced
parens`, `add a dependency`, `lint fails in CI`, `upgrade to 1.12` — instead
  of restating the domain. `clojure-editing` leads with whole-form edits and
  parse or bracket repair; `clojure-versions` asks whether a form is available
  in the project's version rather than assuming 1.12+; `clojure-style` drops
  its dialect list and leaves formatter and linter setup to `clojure-tooling`.
- README: the Skills table rows follow the new descriptions, the `Examples`
  section is removed, and the license badge separates the licenses with commas
  instead of an SPDX `AND` chain. `apm.yml` keeps the SPDX union.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.9.2 --target agent-skills
```

**Full Changelog**: [v0.9.1...v0.9.2][0.9.1...0.9.2]

[0.9.1...0.9.2]: https://github.com/just-sultanov/clojure-skills/compare/v0.9.1...v0.9.2

## [0.9.1] - 2026-11-30

A correction release for the new Babashka skill.

### Fixed

- `clojure-babashka`: `cheshire.core/generate-string` takes its options map as
  the second argument; the JSON reference now shows `:pretty` correctly.
- `clojure-babashka`: pod messages are bencode with EDN, JSON, or transit
  payloads, and stderr is logs; a valid EDN pod is no longer described as a
  protocol error.
- `clojure-babashka`: `bb describe` is not the SCI version source; the nREPL
  default address is `localhost:1667`.
- `clojure-babashka`: the `:exec-fn` task example uses `serve`, so it no longer
  shadows the built-in `run` command.
- `clojure-babashka`: YAML `:load-all` returns a sequence, not a vector.
- `clojure-babashka`: the HTTP streaming example requires `clojure.java.io`.
- `clojure-babashka`: `clojure.test.check` and `clj-yaml.core` are stated with
  their `bb describe` feature gates.

### Changed

- `clojure-babashka`: adds MIT attribution for `babashka.cli` 0.12.92 and
  `babashka/http-client` 0.4.26; the skill license is now
  `EPL-1.0 AND CC-BY-SA-4.0 AND MIT`, and the sync task tracks both
  repositories.
- `clojure-babashka`: duplicated rules moved to one reference each; the
  built-in table is labeled a selection and points to `bb print-deps` and
  `bb describe`.
- `clojure-babashka`: `runtime.md` is split into runtime, REPL, packaging, and
  SCI references.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.9.1 --target agent-skills
```

**Full Changelog**: [v0.9.0...v0.9.1][0.9.0...0.9.1]

[0.9.0...0.9.1]: https://github.com/just-sultanov/clojure-skills/compare/v0.9.0...v0.9.1

## [0.9.0] - 2026-11-30

A new skill for Babashka scripting, built around the namespaces the binary
already ships.

### Added

- `clojure-babashka`: Babashka runtime and project workflow — exec modes,
  scripts, `bb.edn` paths/deps/pods, tasks, the built-in libraries, child
  processes, HTTP, data formats, CLI arguments, testing, and packaging. The
  skill treats a built-in namespace as the default and adds a dependency only
  for what the binary lacks.
- `clojure-babashka` source sync: `mise run clojure-babashka:diff` and
  `.github/workflows/clojure-babashka-sync.yml` track `babashka/babashka` and
  `babashka/book`.

### Changed

- The package license union adds `CC-BY-SA-4.0` because the new skill adapts
  the Babashka book; the skill carries the EPL 1.0 and CC BY-SA 4.0 texts and
  the attribution in its own `NOTICE.md`.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.9.0 --target agent-skills
```

**Full Changelog**: [v0.8.5...v0.9.0][0.8.5...0.9.0]

[0.8.5...0.9.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.8.5...v0.9.0

## [0.8.5] - 2026-11-30

### Fixed

- `clojure-deps`, `clojure-repl`: `-A` applies aliases in every exec mode,
  not only to a REPL. A lone `clj -A:alias` starts a REPL unless the alias
  carries `:main-opts`, which run as a deprecated main that the CLI warns
  about; `clojure-repl` documents the REPL slice of the same behavior.
- `clojure-versions`: the 1.13 destructuring reference names the minimum
  clj-kondo that parses the new forms, 2026.10.26; older versions report
  false findings on valid forms, so update the linter.
- `clojure-tooling`: the clojure-lsp global settings path is
  `~/.config/clojure-lsp/config.edn`; the legacy `~/.lsp/config.edn` is
  still read but deprecated.
- The `clojure-deps` and root `NOTICE.md` change logs no longer claim the
  upstream guide shows a REPL-only `-A`; they record the deprecated `-A`
  main, which the upstream reference does not mention.

### Changed

- `clojure-deps`: the implicit-main rule lives in the CLI reference only;
  the duplicate in the troubleshooting reference is gone.

## [0.8.4] - 2026-11-30

### Fixed

- `clojure-editing`: `--help` anywhere in the arguments prints help and exits
  0 without performing the edit; previously it printed help and then wrote the
  file.
- `clojure-editing`: `--eol keep-majority` folds a lone CR into the dominant
  style, so a CRLF file with one stray CR keeps CRLF endings instead of
  flipping to mixed LF.
- `clojure-editing`: a `2` exit for an ambiguous `--in` level or address lists
  the matches with `file:row:col` and a preview, as `--at`, `--line`, and
  `--var` already do.
- `clojure-editing`: the fixture test hooks (`FORM_TEST_HOOK`) are armed only
  when the test runner sets `FORM_TEST_NONCE`, so a stray variable in a user
  environment can no longer touch a file.

### Changed

- `clojure-editing`: the `--help` text lists `--in` under Narrowing instead of
  as a standalone address, and a cljfmt run whose output does not parse
  carries the `--no-format` hint.
- `clojure-editing`: deduplicated the `--force`, placeholder, and exit-code
  rules between `SKILL.md` and the references; each rule now lives in one
  place, and `results.md` no longer claims that `check` findings go to stderr.

## [0.8.3] - 2026-11-30

### Added

- `clojure-editing` resolves mixed line endings with
  `--eol keep-majority|normalize` and selects a `.cljc` reader-conditional
  branch with `--feature :clj`.

### Changed

- `clojure-style` marks the function-size and composition advice as guidance
  rather than rules.
- `clojure-editing` states the embedding rights model: the script edits the
  path it is given and the project owns review and ownership rules.
- The sync workflow reads every open issue, closes superseded duplicates, and
  shows only changed files the skill cites.

### Fixed

- `clojure-editing` maps pair-parity positions through the edited span, so a
  replacement that moves one violation and adds another at the same count is
  refused instead of passing.

## [0.8.2] - 2026-11-30

Review fixes across all six skills: the editing guard is fast on large files,
`%%` behaves the same in every command, the build example honors `:version`,
and the version matrix carries every gate other skills cite.

### Added

- `clojure-editing` addresses `deftest` with `--var`, and golden fixtures pin
  a `format` string with `%%`, a missing `--in` value, and a `--help` payload.
- `clojure-versions` records the 1.12.0 `add-lib`/`add-libs`/`sync-deps`,
  `invoke-tool`, and `current-basis` gates, plus the 1.13 `req!` function.

### Changed

- `clojure-editing` expands `%%` to one `%` only in live code; inside a
  string, regex, comment, or `#_` it stays `%%`, so `replace` keeps
  `(format "%d%%" n)`. The payload example writes `100%` again.
- The preservation scan computes line starts once per text; a 4000-line edit
  runs in 0.17s and an 8000-line edit in 0.29s instead of seconds.
- `clojure-deps` threads `:version` through `artifact-version`, the jar and
  uber filenames, and `write-pom`; `jar` cleans first. The `compile` target is
  `compile-java`, the invalid `-T:lint` example is gone, and the CLI cache,
  `-Sdescribe`, and POSIX quoting are documented.
- `clojure-style` gives every replacement row a precondition; `:pre`/`:post`
  are for internal invariants only, reflection claims are qualified, testing
  caveats name the alpha and an existing matcher-combinators dependency,
  `case` tests are unevaluated literals, examples no longer bind `name`, and
  the `empty?` advice is scoped to counted collections.
- `clojure-tooling` pins cljfmt through a `-T:cljfmt` alias, aligns the CI
  example with pinned versions and `hashFiles('deps.edn')`, qualifies
  clojure-lsp's embedded tools, and shows the baseline config values.
- `clojure-versions` selects the Clojure line instead of the first `-Stree`
  row, counts the six 1.13 functions, uses `Long/parseLong`, and notes that
  `compile` writes `classes/`. The current 1.13 alpha is named once, in the
  version matrix, and the other references point to it.
- `clojure-repl` makes the start step observable with `(ns-name *ns*)`.
- CI runs the editing tests on macOS, takes the babashka and cljfmt pins from
  `mise.toml`, adds concurrency and timeouts, and makes release check that the
  tag is on `main`; the sync workflow keeps one issue per upstream and quotes
  the commit list.
- README states that `clojure-editing` needs Babashka and POSIX, and names
  APM 0.39.

### Fixed

- `form replace` no longer turns `(format "%d%%" n)` into `(format "%d%" n)`,
  and repeated `%0` in one string is restored rather than partly replaced.
- `form` detects user extended attributes again, so the promised warning
  prints once when they would be lost, and not at all on a plain file.
- `clj -T:build jar :version '"1.2.3"'` writes `lib1-1.2.3.jar` and a pom with
  `1.2.3`; `uber` follows the same value.
- A trailing `--in` reports `--in needs a value`, a `--help` payload no longer
  prints help, and the `FORM_LOG` writer uses cheshire, so control characters
  cannot produce invalid JSON.
- `clojure-deps` no longer offers the invalid `clj -T:lint run --lint` example.
- `clojure-versions` has rows for the `add-lib` and `invoke-tool` gates that
  `clojure-repl` and `clojure-deps` point at.
- `--var my-test` finds a `deftest` instead of reporting no such var.
- The README names the APM minor version instead of a patch the toolchain
  does not pin.

## [0.8.1] - 2026-11-28

The README and the notice files, rendered.

### Changed

- The root `NOTICE.md` and every skill `NOTICE.md` carry the `.md` extension:
  the content is Markdown, and GitHub renders only recognized extensions. The
  blocks, pins, and dates are unchanged; the notice tooling, the sync
  workflows, and the release bundle check read `NOTICE.md`.
- The root `NOTICE.md` states the adaptation copyright and the
  community-project status once each, instead of one `### Adaptation` and one
  `### Status` block per skill; the upstream blocks and pins are unchanged.
- The README license section names the package union and links
  `NOTICE.md`, instead of restating the per-skill upstream map.
- The README is consumer-facing only: the six per-skill blurbs, the repository
  layout tree, the release flow, the development detail, and the per-skill
  attribution paragraphs moved out in favour of a compact example section and
  links to `AGENTS.md`, `CONTRIBUTING.md`, and `NOTICE.md`, which own that
  detail. `CONTRIBUTING.md` links the release rules in `AGENTS.md` instead of
  the cut README anchor.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.8.1 --target agent-skills
```

**Full Changelog**: [v0.8.0...v0.8.1][0.8.0...0.8.1]

[0.8.0...0.8.1]: https://github.com/just-sultanov/clojure-skills/compare/v0.8.0...v0.8.1

## [0.8.0] - 2026-11-28

One rules section per reference, and a tighter README.

### Changed

- The `clojure-repl` and `clojure-deps` references carry one rules section
  each: every file's trailing `Rules` section was folded into its `Ground
rules`, dropping the items that restated a ground rule, so no rule is
  stated twice in one file.
- The README `clojure-editing` blurb no longer names a harness-specific Read
  tool, and the Development section links `CONTRIBUTING.md` instead of
  restating what `docs:check` enforces.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.8.0 --target agent-skills
```

**Full Changelog**: [v0.7.0...v0.8.0][0.7.0...0.8.0]

[0.7.0...0.8.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.7.0...v0.8.0

## [0.7.0] - 2026-11-28

Structural editing, and one body shape for the whole package.
`clojure-editing` ships the `form` CLI: one babashka script that addresses a
form as text and owns brackets, layout, and validity.

### Added

- `clojure-editing`, a skill for whole-form edits with `form check`,
  `replace`, `insert`, `append`, and `remove`; `--at`, `--line`, `--var`, and
  repeatable `--in` addressing; `%0`/`%%` in `replace`; pair-aware layout and
  parity; and a preservation guard for comments and `#_`.
- Payload and addressing rules: `--at` is tree equality over the written
  form; `--line` picks a wrapper ahead of its target; a digit-led `--in`
  level parses as an address; a live `%0` or `%%` token is a usage error in
  `insert`/`append`; and a comment or `#_` outside the payload forms warns
  instead of dropping silently.
- `form` as one self-contained `scripts/form.clj` with no `:deps`, plus
  `clojure.test` primitives and a 54-case golden fixture runner.
- Pins for babashka 1.13.230 and cljfmt 0.16.6, a `clojure-editing` CI job,
  and `clojure-editing:test` in `mise run check`.

### Changed

- `clojure-repl`, `clojure-deps`, `clojure-tooling`, and `clojure-versions`
  match the `clojure-style` body shape: no SKILL.md restates rules its
  references own. The four skills lost their `Rules` sections and the ground
  rules a reference already carries, every workflow step links the reference
  that owns its detail at the point of need, and `clojure-versions` keeps only
  its two reporting conventions ("state the gate inline", "name the alpha").
  The one rule no reference had, "do not mix build tools", moved to the
  `deps-edn` reference.
- `clojure-style` names `clojure-editing` in Related skills.
- `clojure-editing` uses the `## References` heading and `- [ ]` checklist
  items like the rest of the package.
- The repository dogfoods `clojure-tooling`: the root `.cljfmt.edn` is the
  shipped asset copied in place, `mise run lint` runs `cljfmt check` before
  `clj-kondo --lint` on every skill's Clojure sources, `.clj-kondo/config.edn`
  is committed with the cache ignored, and `.lsp/config.edn` points
  clojure-lsp at the same config files.

### Verification

Run with cljfmt 0.16.6, clj-kondo 2026.10.26, babashka 1.13.230, and
OpenJDK 21.0.13.1:

```text
$ bb --config .apm/skills/clojure-editing/scripts/bb.edn run test
Ran 18 tests containing 83 assertions.
0 failures, 0 errors.
$ bin/clojure-editing/test
clojure-editing:test: 54 fixture case(s) passed
```

The `doc-examples` golden fixture runs every published example with `bb` and
the script path prepended, so the commands in the `clojure-editing`
references are pinned by a real run. Under the root `.cljfmt.edn`:

```text
$ cljfmt check <skill sources>
All source files formatted correctly
$ clj-kondo --lint <skill sources>
linting took 238ms, errors: 0, warnings: 0
```

`mise run check` passes end to end: format, lint, docs, notices, the APM
audit and pack, and both test suites.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.7.0 --target agent-skills
```

**Full Changelog**: [v0.6.0...v0.7.0][0.6.0...0.7.0]

[0.6.0...0.7.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.6.0...v0.7.0

## [0.6.0] - 2026-11-27

REPL workflow. `clojure-repl` owns the interactive session: launch, reload,
inspect, add a library, debug, and shut down.

### Added

- `clojure-repl`, a skill for starting a Clojure REPL and working in it: one
  workflow, a checklist, and five references for starting, reloading,
  inspecting, `add-lib`, and debugging.
- Two pinned upstreams, `clojure/clojure-site` and `clojure/clojure`, both
  EPL-1.0, with a `LICENSE`, a `NOTICE` that ships with the skill, a sync
  workflow, and `mise run clojure-repl:diff`.
- Coverage of `clojure.main` and socket REPLs, `require :reload`, the REPL
  result vars, `tap>`, the 1.12 `add-lib`/`add-libs`/`sync-deps` flow, and
  REPL and launcher error reporting.

### Changed

- The README Why list, Skills table, and license section name
  `clojure-repl`; the root `NOTICE` records the new pins and the adaptation,
  and `AGENTS.md` lists the skill in the adaptations table. The package
  license is unchanged: the new skill is EPL 1.0, already in the union.

### Verification

Run with Clojure CLI 1.12.7.1681, Clojure 1.12.7, and JDK 21.0.13.1 against a
project with `src/myproject/person_names.clj` and a socket server on port
5561:

```text
$ clojure -M -e '*clojure-version*'
{:major 1, :minor 12, :incremental 7, :qualifier nil}
$ printf "(require '[myproject.person-names])\n..." | clojure -M
user=> nil
user=> "Ann"
user=> [org.clojure/data.json]
user=> nil
user=> "{\"a\":1}"
$ printf '(+ 2 3)\n:repl/quit\n' | nc -w 8 127.0.0.1 5561
user=> 5
```

The reload reference was checked on the same project: after a function
changed from `:one` to `:two`, `(require 'myproject.reloadable :reload)`
returned `:two`; a var deleted from the file still resolved while a
`defonce` kept its old value; a record instance created before a reload was
not an `instance?` of the redefined record. `add-lib` outside a REPL threw
`add-libs is only available at the REPL`, and a launcher error printed its
full report only with `--report stderr`.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.6.0 --target agent-skills
```

**Full Changelog**: [v0.5.0...v0.6.0][0.5.0...0.6.0]

[0.5.0...0.6.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.5.0...v0.6.0

## [0.5.0] - 2026-11-27

Dependencies. `clojure-deps` owns `deps.edn`, the Clojure CLI, tool
invocation, and `tools.build`.

### Added

- `clojure-deps`, a skill for changing `deps.edn` and the Clojure CLI: one
  workflow, a checklist, and five references for the file format, the CLI,
  tools, builds, and troubleshooting.
- Four pinned upstreams, `clojure/clojure-site`, `clojure/tools.deps`,
  `clojure/tools.build`, and `clojure/clojure`, with an EPL 1.0 `LICENSE`, a
  `NOTICE` that ships with the skill, a sync workflow, and
  `mise run clojure-deps:diff`.
- Coverage of the current exec modes (`-M`, `-X`, `-T`), coordinate types,
  alias merge rules, installed tools and `invoke-tool`, and `tools.build`
  targets for jars and uberjars.

### Changed

- The README Skills table and license section name `clojure-deps`; the root
  `NOTICE` records the new upstream pins and the adaptation, and `AGENTS.md`
  lists the skill in the adaptations table.

### Verification

Run in a scratch project with a `deps.edn`, `build.clj`, a `-main`, and a
`:build` alias using `tools.build` 0.10.14:

```text
$ clojure -Srepro -Stree
org.clojure/clojure 1.12.7
  . org.clojure/spec.alpha 0.5.238
  . org.clojure/core.specs.alpha 0.4.74
$ clojure -Srepro -M:run
started :ok
$ clojure -Srepro -X clojure.core/prn :ok true
{:ok true}
$ clojure -Srepro -T:build jar && unzip -l target/lib1-0.1.0.jar
... META-INF/maven/my/lib1/pom.xml
... app.clj
$ clojure -Srepro -T:build uber && java -jar target/lib1-0.1.0-standalone.jar
started :ok
$ clojure -Srepro -M -e \
    "(require '[clojure.tools.deps.interop :as i]) \
     (prn (i/invoke-tool {:tool-alias :build :fn 'build/describe \
                          :args {:env :dev}}))"
{:version "0.1.0", :params {:env :dev}}
```

## [0.4.0] - 2026-11-27

Tooling split. `clojure-tooling` owns tool setup and execution, and
`clojure-style` no longer claims it.

### Added

- `clojure-tooling`, a skill for installing and configuring cljfmt, clj-kondo,
  clojure-lsp, EditorConfig, and the format and lint steps of CI: one
  workflow, a review checklist, and four references for cljfmt, clj-kondo, the
  editor, and CI.
- The baseline `.cljfmt.edn` asset, with its header updated to describe a
  project baseline rather than the style guide.
- Three pinned upstreams, `weavejester/cljfmt`, `clj-kondo/clj-kondo`, and
  `clojure-lsp/clojure-lsp`, with a `LICENSE` carrying EPL 1.0 and MIT, a
  `NOTICE` that ships with the skill, a sync workflow, and
  `mise run clojure-tooling:diff`.

### Changed

- `clojure-style` now ends its description with "applying the project's
  formatter and linter" instead of "configuring cljfmt and clj-kondo"; the
  README Skills row and the `.editorconfig` pointer follow it.
- `references/tooling.md` and `assets/cljfmt.edn` moved out of
  `clojure-style`; the reference map names `clojure-tooling`, and the layout
  and dialect references point at it by skill name.
- The package license is `Apache-2.0 AND CC-BY-3.0 AND EPL-1.0 AND MIT`;
  `apm.yml`, the README badge and license section, the root `NOTICE`, and
  `AGENTS.md` carry the union.

### Relicensed

- The tooling prose and the `.cljfmt.edn` asset were original to
  `clojure-style` under CC BY 3.0 and are EPL-1.0 in `clojure-tooling`. Tags
  released before the move, up to `v0.3.0`, keep the CC BY 3.0 copies. The
  move commit and both `NOTICE` files record the change.

### Verification

Run in a scratch project with the moved asset copied as `.cljfmt.edn`:

```text
$ cljfmt check .
src/verify/core.clj has incorrect formatting
-      (mapv (fn [x] (+ x y)) xs)))
+    (mapv (fn [x] (+ x y)) xs)))
1 file(s) formatted incorrectly
exit=1
$ cljfmt fix . && cljfmt check .
Reformatted src/verify/core.clj
All source files formatted correctly
$ clj-kondo --lint src   # trimmed to the finding discussed here
src/verify/core.clj:8:16: warning: Shadowed var: verify.core/x
exit=2
```

`Shadowed var` appears only after `:shadowed-var` is enabled, because that
optional linter is off by default; `:config-in-ns` removed it for the
namespace. In the same tree, `clojure-lsp format --dry` printed
`Nothing to format!` and `clojure-lsp diagnostics --fail-level error` exited 0
with the unused-namespace warning.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.4.0 --target agent-skills
```

**Full Changelog**: [v0.3.0...v0.4.0][0.3.0...0.4.0]

[0.3.0...0.4.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.3.0...v0.4.0

## [0.3.0] - 2026-11-27

Version-aware skill. `clojure-versions` joins the package and `clojure-style`
points at it for everything a release added after 1.11.

### Added

- `clojure-versions`, a skill for Clojure version features and upgrades:
  a matrix of every form introduced from 1.11.0 through 1.13.0-alpha11, with
  the first release, the status, and the change log entry or release post it
  came from.
- Seven references: Java interop added in 1.12, 1.13 destructuring, 1.13 core
  additions, the upgrade procedure, the Java baseline, function serialization,
  and how to verify a version claim with a command.
- Two pinned upstreams, `clojure/clojure-site` and `clojure/clojure`, both
  EPL-1.0, with a `LICENSE` and a `NOTICE` that ships with the skill; a sync
  workflow and `mise run clojure-versions:diff`.
- A `Related skills` section in `clojure-style`, and a one-line pointer in its
  interop, collections, and testing references.

### Changed

- `clojure-style` drops its private-var guidance and moves its pin to the
  guide revision that removed those two sections.
- `clojure-style` says in its scope note that the 1.12 interop and 1.13
  destructuring live in `clojure-versions`, so the adapted guide stays pinned
  to what it actually covers.
- The package license is `Apache-2.0 AND CC-BY-3.0 AND EPL-1.0`; `apm.yml`,
  the README badge and license section, and `AGENTS.md` carry the union.
- `AGENTS.md` body order now includes `Related skills` before the reference
  map, and its adaptations table lists the new skill.

### Fixed

- `clojure-versions` does not teach `:defaults`: it shipped in
  `1.13.0-alpha4`, was removed in `1.13.0-alpha9`, and the upstream
  destructuring page still shows it.
- `transform-keys` is `clojure.walk/transform-keys`, not a `clojure.core`
  function, and the skill says so.
- The shared sync workflow now passes the skill's declared license to the
  NOTICE validator, so an adapted skill's sync check does not report a missing
  `license:` line for itself.

### Verification

Both upgrade runs replay from the commands in
`.apm/skills/clojure-versions/references/migration.md`:

```text
$ clojure -M -e '*clojure-version*'
{:major 1, :minor 11, :incremental 1, :qualifier nil}
$ clojure -Stree | head -1
org.clojure/clojure 1.11.1
# after the deps.edn bump to 1.12.7
$ clojure -Stree | head -1
org.clojure/clojure 1.12.7
$ clojure -M -e '(empty? (reify clojure.lang.Counted (count [_] 0)))'
true
# 1.11.1 answers the same expression with:
# Don't know how to create ISeq from: ...
```

```text
$ clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.13.0-alpha11"}}}' \
    -M -e '*clojure-version*'
{:major 1, :minor 13, :incremental 0, :qualifier "alpha11"}
```

Every 1.13 example in the skill was run on `1.13.0-alpha11`; the 1.12 examples
on `1.12.7`; the `empty?` difference on both `1.11.1` and `1.12.7`.

### Install

```bash
apm install just-sultanov/clojure-skills#v0.3.0 --target agent-skills
```

**Full Changelog**: [v0.2.3...v0.3.0][0.2.3...0.3.0]

[0.2.3...0.3.0]: https://github.com/just-sultanov/clojure-skills/compare/v0.2.3...v0.3.0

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
