# Roadmap: version-aware and workflow skills

- **Package:** `clojure-skills` 0.6.0
- **Date:** 2026-11-27

## Summary

`clojure-skills` ships `clojure-style`, a CC BY 3.0 adaptation of The Clojure
Style Guide. The guide covers neither the Java interop and map destructuring
added in Clojure 1.12 and 1.13 nor the project workflows agents need around a
codebase.

This roadmap adds four skills and moves tooling setup out of `clojure-style`.
Version deltas stay out of the adapted guide so its pin and license remain
true, and every skill installs independently.

Releases: 0.2.2 for multi-pin notice tooling, then 0.3.0
`clojure-versions`, 0.4.0 `clojure-tooling`, 0.5.0 `clojure-deps`, and 0.6.0
`clojure-repl`.

Phases 1 to 5 shipped: v0.2.2 (multi-pin notices), v0.2.3 (release hygiene),
v0.3.0 (`clojure-versions`), v0.4.0 (`clojure-tooling`), v0.5.0
(`clojure-deps`), and v0.6.0 (`clojure-repl`).

## Package today

- Five skills: `clojure-style` (a workflow, a replacement table, a review
  checklist, and 19 topic references), `clojure-versions` (a version matrix,
  seven references, and an upgrade procedure), `clojure-tooling` (a workflow,
  a checklist, four references, and the baseline `cljfmt.edn`),
  `clojure-deps` (a workflow, a checklist, and five references for
  `deps.edn`, the CLI, tools, builds, and troubleshooting), and
  `clojure-repl` (a workflow, a checklist, and five references for starting,
  reloading, inspecting, adding a library, and debugging).
- `clojure-style` is CC-BY-3.0 and pinned to The Clojure Style Guide revision
  `4e097fe` (2026-11-27); `clojure-versions` is EPL-1.0 and pins
  `clojure/clojure-site` and `clojure/clojure`; `clojure-tooling` is
  EPL-1.0 AND MIT and pins `weavejester/cljfmt`, `clj-kondo/clj-kondo`, and
  `clojure-lsp/clojure-lsp`; `clojure-deps` is EPL-1.0 and pins
  `clojure/clojure-site`, `clojure/tools.deps`, `clojure/tools.build`, and
  `clojure/clojure`; `clojure-repl` is EPL-1.0 and pins
  `clojure/clojure-site` and `clojure/clojure`. The pins travel in each skill
  `NOTICE`.
- The package is Apache-2.0 except for the adapted skills; `apm.yml` declares
  `Apache-2.0 AND CC-BY-3.0 AND EPL-1.0 AND MIT`.
- Latest stable Clojure is 1.12.7 (2026-11-18); latest dev release is
  1.13.0-alpha11 (2026-10-27).

## Version facts

Verified against the release notes on 2026-11-27. Re-verify on every Clojure
release; the matrix records the source.

- 1.11.0 added `clojure.math`, `update-keys`, `update-vals`, `:as-alias`,
  `parse-long`/`parse-double`/`parse-boolean`/`parse-uuid`, and
  `random-uuid`.
- 1.12.0 added qualified methods and method values, `:param-tags`, array class
  symbols, functional interface conversion, `IDeref` as `Supplier`, Java
  stream helpers, `clojure.java.process`, and
  `partitionv`/`partitionv-all`/`splitv-at`.
- 1.12.5, 1.12.6, and 1.12.7 are patch releases with no new syntax. 1.12.7
  disables function serialization and deserialization by default
  (GHSA-x4c4-68gp-vrhc).
- 1.13.0 alphas added checked map destructuring (`:keys!`, `:syms!`, `:strs!`,
  `&` keys), `:select`, `:all`, `:missing`, `:excess`, `:req!`, `selector`,
  a Java 17 baseline, and new core functions. The appendix lists the exact
  alpha for each feature.
- `changes.md` covers 1.11.0 through 1.12.7. The 1.13 facts come from the
  alpha release posts.
- The pinned guide names three version-specific points: `clojure.math` (1.11),
  `empty?` on counted collections (1.12), and `ExceptionInfo` auto-import
  (1.13). It does not cover the new interop or destructuring syntax.

## Scope

Goals:

- Cover 1.12+ interop, 1.13 destructuring, and new core functions without
  contaminating the upstream adaptation.
- Separate tool setup from style rules.
- Add the version, dependency, and REPL workflows agents use in practice.
- Keep every skill independently installable and self-contained.
- Keep the package license equal to the union of the skill licenses.

Non-goals:

- No `clojure-idioms` and no style/idiom split.
- No standalone `clojure-interop` or `clojure-destructuring`.
- No `clojure-testing`, `clojure-spec`, or `clojure-security` in this cycle.
- No standalone `clojure-build`; `tools.build` lives in `clojure-deps`.
- No nREPL or editor integration; `clojure-repl` covers `clojure.main` and
  the socket REPL.
- No whole-site adaptation or sync for `clojure-site`; adapt only the pages a
  skill cites, under EPL-1.0.

## Design principles

1. **Split by source of truth, not by topic.** Adapted rules, original
   language features, and project workflows have different owners and update
   cadences.
2. **One rule, one skill.** At a boundary, name the other skill in plain
   text. A fact has one home; a procedure may restate it in one line and name
   the owner.
3. **Self-contained skills.** A consumer installs one skill with `--skill`.
   Name another skill in prose; never link to another skill's file.
4. **Version gates are explicit.** Say which version a form requires, and do
   not present alpha syntax as general guidance.
5. **Stable names.** A name is selected with `apm install --skill`; it does
   not change after the first release.

## Naming

Every skill is selected with `apm install --skill <name>`.

- **`clojure-<task>`**, lowercase, hyphenated. The prefix keeps the package
  readable when five skills appear in one list.
- **No version numbers and no age words.** `1-13`, `modern`, `new`, and
  `latest` read as stale within a year.
- **No `-and-`.** Widen the description instead.
- **The second token is unique.** The set is `style`, `versions`, `tooling`,
  `deps`, `repl`.
- **Name the task.** `versions` owns the whole version story: facts, gates,
  and migration, with version detection as the first step of both workflows.

## Portfolio

| Skill              | `description:`                                                                                                                                                                                                                                                                  |
| ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `clojure-style`    | Clojure style and idiom checks — use when writing, reviewing, formatting, or refactoring Clojure code in any dialect (.clj, .cljs, .cljc, .cljx, .cljr, .bb, .cljd, .clje, .jank, .lg, .lpy), choosing between idiomatic forms, or applying the project's formatter and linter. |
| `clojure-versions` | Clojure version features and upgrades — use when a project targets 1.12+, code may use 1.13 destructuring or another version-gated form, or a Clojure or JDK version bump is planned.                                                                                           |
| `clojure-tooling`  | Installing and configuring Clojure formatting, linting, and editor tooling — use when setting up or repairing cljfmt, clj-kondo, clojure-lsp, EditorConfig, or the format and lint steps of CI.                                                                                 |
| `clojure-deps`     | Changing `deps.edn` and the Clojure CLI — use when adding coordinates or aliases, choosing exec modes, running tools, inspecting the classpath, or packaging jars and uberjars with `tools.build`.                                                                              |
| `clojure-repl`     | Starting a Clojure REPL and working in it — use when launching or connecting `clojure.main` or a socket REPL, reloading namespaces, inspecting state, adding a library interactively, or debugging an exception at the REPL.                                                    |

## Boundaries

When a rule fits two rows, move it to the owner instead of copying it.

| Topic                                                                   | Owner              | Not in                            |
| ----------------------------------------------------------------------- | ------------------ | --------------------------------- |
| Layout, naming, `ns`, functions, baseline idioms, collections, records  | `clojure-style`    | —                                 |
| Baseline JVM interop: type hints, reflection, `import`, `doto`, fields  | `clojure-style`    | `clojure-versions`                |
| Reading `.cljfmt.edn` and `.clj-kondo/config.edn` for conventions       | `clojure-style`    | `clojure-tooling`                 |
| Running the formatter and linter the project already configures         | `clojure-style`    | `clojure-tooling`                 |
| Test style: `clojure.test` structure, fixtures, naming                  | `clojure-style`    | `clojure-deps`                    |
| 1.12 qualified methods, method values, array classes, FI conversion     | `clojure-versions` | `clojure-style`                   |
| 1.12 `Supplier`, stream helpers, `clojure.java.process`, `partitionv`   | `clojure-versions` | `clojure-style`                   |
| 1.13 checked destructuring, `selector`, new core functions              | `clojure-versions` | `clojure-style`                   |
| What changed in a release, version gates, migration order, JDK baseline | `clojure-versions` | `clojure-style`, `clojure-deps`   |
| Version detection: `*clojure-version*`, `clj -Sdescribe`, lockfile, JDK | `clojure-versions` | `clojure-deps`, `clojure-tooling` |
| Installing and configuring cljfmt, clj-kondo, clojure-lsp, EditorConfig | `clojure-tooling`  | `clojure-style`, `clojure-deps`   |
| CI format and lint steps                                                | `clojure-tooling`  | `clojure-deps`                    |
| `deps.edn` coordinates, alias semantics, exec modes, `invoke-tool`      | `clojure-deps`     | `clojure-tooling`, `clojure-repl` |
| Test runner configuration in `deps.edn`                                 | `clojure-deps`     | `clojure-style`                   |
| CI build, test, release artifacts, JDK and CI images                    | `clojure-deps`     | `clojure-tooling`                 |
| `tools.build`: `build.clj`, `write-pom`, `copy-dir`, `jar`, `uber`      | `clojure-deps`     | `clojure-repl`                    |
| REPL launch: `clj`, `clojure.main`, socket REPL                         | `clojure-repl`     | `clojure-deps`                    |
| Interactive session: reload, inspect, `add-lib`, debug                  | `clojure-repl`     | `clojure-deps`                    |
| `add-lib`, `add-libs`, `sync-deps` as REPL-only actions                 | `clojure-repl`     | `clojure-deps`                    |

`invoke-tool` is a tools.deps API and carries the 1.12 gate that
`clojure-versions` owns; `clojure-repl` uses it through `add-lib`.

## Upstreams and licensing

An original skill is Apache-2.0 and carries no `NOTICE` or `LICENSE`. Every
adapted skill carries a `NOTICE` with one block per adapted upstream and a
`license:` line in `SKILL.md`.

```text
## <owner>/<repo>
- Upstream: <owner>/<repo>
- Source: <url>
- Author: <author and contributors>
- License: <SPDX id>
- Pinned revision: <40-hex sha> (<YYYY-MM-DD>)
```

Rules:

- **The license follows the source.** Copying or close paraphrase keeps the
  upstream license and ships its text. An independently written summary with
  a citation can stay Apache-2.0. Treat close paraphrase as adapted.
- **EPL-1.0 is EPL-1.0.** A skill that adapts an EPL-1.0 source declares
  EPL-1.0, not Apache-2.0 with a note.
- **One `LICENSE` per skill, one section per upstream.** Headings name the
  upstream; `license:` is the SPDX union, such as `EPL-1.0 AND MIT`.
- **Pin only what is adapted; cite the rest.** Every pin names its repository.
  `bin/<skill>/diff` and the sync workflow read `Upstream` and
  `Pinned revision`, iterate every block, and share one parser.
- **`clojure-site` is not one blob.** Pin the repository revision, sync only
  the cited paths under `content/reference/`, `content/guides/`, and the named
  posts under `content/news/`.
- **The package license is the union.** Update `apm.yml`, the README badge and
  license section, the root `NOTICE`, and `AGENTS.md` in the same commit.
- **`docs:check` enforces the format.** A `NOTICE` requires `license:` and a
  complete block per upstream; a non-Apache `license:` requires `LICENSE`; a
  pin must sit inside its `## <skill>` section in the root `NOTICE`.

| Skill              | Adapted upstreams                                                                                                                                                      | `license:`      | Sync                                  |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------- | ------------------------------------- |
| `clojure-style`    | `bbatsov/clojure-style-guide` (`README.adoc`)                                                                                                                          | CC-BY-3.0       | monthly                               |
| `clojure-versions` | `clojure/clojure-site` (`java_interop.adoc`, `destructuring.adoc`, `special_forms.adoc`, 1.12.x and 1.13 alpha posts); `clojure/clojure` (`changes.md`, 1.11.0–1.12.7) | EPL-1.0         | cited site paths, posts, `changes.md` |
| `clojure-tooling`  | `weavejester/cljfmt`; `clj-kondo/clj-kondo`; `clojure-lsp/clojure-lsp`                                                                                                 | EPL-1.0 AND MIT | per tool                              |
| `clojure-deps`     | `clojure-site` (`deps_and_cli.adoc`, `clojure_cli.adoc`, `deps_edn.adoc`, `tools_build.adoc`); `clojure/tools.deps`; `clojure/tools.build`                             | EPL-1.0         | site paths, repos                     |
| `clojure-repl`     | `clojure-site` (`content/guides/repl/`, `repl_and_main.adoc`); `clojure/clojure` (`repl.clj`, `repl/deps.clj`, `tools/deps/interop.clj`)                               | EPL-1.0         | site paths, repo                      |

The package license becomes
`Apache-2.0 AND CC-BY-3.0 AND EPL-1.0 AND MIT`.

The tooling prose and `cljfmt.edn` are original. The move relicenses them to
EPL-1.0 in `clojure-tooling`; tags released before the move keep their CC BY
3.0 copies. The move commit and both `NOTICE` files record the change.

## Skill plans

### `clojure-style`

Remains the baseline for every supported version: layout, naming, `ns` shape,
functions, baseline idioms, collections, records, mutation, math and strings,
exceptions, macros, metadata, comments, docstrings, testing style, baseline
interop, and dialects.

Phase 2:

- Add a `Related skills` section after the checklist and before the reference
  map, plus a scope note saying 1.12+ interop and 1.13 destructuring live in
  `clojure-versions`.
- Repeat the pointer in one line at the top of `references/interop.md` and
  `references/collections.md`.
- Keep the `ExceptionInfo` rule in `references/testing.md` with a one-line
  1.13 gate that names `clojure-versions`; the version fact itself lives in
  `clojure-versions`.
- Keep the rule to run the project's formatter and linter and the
  `cljfmt`/`clj-kondo` checklist item.
- Note the new section in both `NOTICE` change summaries and extend the
  body-order rule in `AGENTS.md` with `Related skills`.

Phase 3:

- Replace "configuring cljfmt and clj-kondo" with "applying the project's
  formatter and linter" in the description, the README Skills row, and the
  root README sentence that points at the tooling reference.
- Move `references/tooling.md` and `assets/cljfmt.edn` to `clojure-tooling`
  and leave a one-line pointer by skill name where the reference was.
- Update the reference map and both `NOTICE` change summaries.
- Record the relicense and the pre-move tags in the move commit and in both
  `NOTICE` files.

`interop.md` keeps type hints, reflection, `import`, `doto`, constructors,
field access, and arrays via `make-array`. The 1.12 additions live in
`clojure-versions`. The skill stays CC-BY-3.0; text added to it is licensed
with the skill.

### `clojure-versions`

Owns the Clojure version story end to end. Both workflows start by
establishing the target version.

Workflow:

1. Establish the current and target version from `*clojure-version*`,
   `clj -Sdescribe`, `deps.edn` or the build file, CI, and the JDK. Done when
   the current version, target version, JDK, build tool, test runner, and
   linter are recorded.
2. Classify every requested form with the matrix as stable, alpha, or
   removed. Done when each form has a version gate and a source.
3. Migrate: inventory, read the release sources, bump and resolve
   dependencies, compile, test, fix breaking changes, update CI images,
   clj-kondo, plugins, and Docker, and record a rollback plan. Done when the
   steps replay with a verification command each.

Version-gated features:

- 1.11: `clojure.math`, `update-keys`, `update-vals`, `:as-alias`, `parse-*`,
  `random-uuid`.
- 1.12: `Class/method`, `Class/.method`, `Class/new`; method values;
  `:param-tags` and `^[...]`; `String/1` and `long/2`; functional interface
  conversion; `IDeref` as `Supplier`; stream helpers; `clojure.java.process`;
  `partitionv`, `partitionv-all`, `splitv-at`.
- 1.13: `:keys!`, `:syms!`, `:strs!`, `&` keys, `:select`, `:all`, `:missing`,
  `:excess`, `:req!`, `selector`; `some-vals`, `merge-deep`,
  `merge-deep-with`, `tap->`, `transform-keys`.

Migration notes: the Java 17 baseline and `ExceptionInfo` auto-import in
1.13, function serialization in 1.12.7, and `empty?` on counted collections in
1.12. `:defaults` never reached a stable release and is not taught.

Git sources: `clojure/clojure-site` (`content/reference/java_interop.adoc`,
`content/guides/destructuring.adoc`, `content/reference/special_forms.adoc`,
and the 1.12.x and 1.13 alpha posts under `content/news/`) and
`clojure/clojure` (`changes.md` for 1.11.0–1.12.7).

References: `versions.md` for the matrix, `interop-1-12.md`,
`destructuring-1-13.md`, `core-additions-1-13.md`, `migration.md`,
`java-baseline.md`, `serialization.md`, `verification.md`. A new version line
gets a new file and a matrix row. The matrix starts at 1.11, the oldest
maintained line.

The skill never teaches 1.13 syntax to a 1.12 project. 1.13 rows stay alpha
until 1.13.0 ships and are re-verified with each alpha. Done when the matrix
covers 1.11–1.13 with a gate and a source per form, and a 1.11 to 1.12.7
migration plus a 1.12.7 to 1.13.0-alpha11 dry run replay from the documented
steps.

### `clojure-tooling`

Owns tool setup and execution:

- cljfmt: `check` and `fix`, baseline config, `:extra-indents`, file patterns,
  dialect caveats.
- clj-kondo: run, config, default linters, false positives, dialect handling,
  CI.
- clojure-lsp and `.editorconfig`.
- CI format and lint steps.

Each tool command appears once with a complete alias recipe. `clojure-deps`
owns alias precedence and the meaning of `-M`, `-X`, and `-T`.

Git sources: `weavejester/cljfmt` (`README.md`, `docs/INDENTS.md`,
`cljfmt/src/cljfmt/config.clj`), `clj-kondo/clj-kondo` (`doc/config.md`,
`doc/linters.md`, `doc/editor-integration.md`, `doc/ci-integration.md`), and
`clojure-lsp/clojure-lsp` (`docs/features.md`,
`docs/all-available-settings.edn`, `docs/clients.md`). EditorConfig is a
specification at <https://editorconfig.org>, not an adapted repository.

References: `cljfmt.md`, `clj-kondo.md`, `editor.md`, `ci.md`. Asset:
`assets/cljfmt.edn`, moved from `clojure-style` with its header updated to
describe the baseline, not the guide. clj-kondo guidance stays prose.

Done when cljfmt and clj-kondo run from a clean checkout and from CI using
only the documented commands.

### `clojure-deps`

Owns `deps.edn`, the Clojure CLI, `tools.deps`, and `tools.build`:

- Coordinates: `:mvn/version`, `:git/url` with `:git/sha` or `:git/tag`,
  `:local/root`.
- Project deps, alias `:extra-deps`, and tool deps.
- Aliases: `:extra-paths`, `:main-opts`, `:exec-fn`, `:exec-args`,
  `:jvm-opts`, `:replace-deps`, `:replace-paths`.
- Exec modes: `-M`, `-X`, `-T`, `-Ttools`; `invoke-tool` for out-of-process
  tool calls.
- Classpath debugging with `-Spath` and `-Stree`.
- Builds with `tools.build`: `build.clj`, `b/write-pom`, `b/copy-dir`,
  `b/jar`, `b/uber`, version from git, and CI artifacts.

Git sources: `clojure/clojure-site` (`content/guides/deps_and_cli.adoc`,
`content/reference/clojure_cli.adoc`, `content/reference/deps_edn.adoc`,
`content/guides/tools_build.adoc`), `clojure/tools.deps` (`README.md`,
`src/main/clojure/clojure/tools/deps.clj`), and `clojure/tools.build`
(`README.md`, `src/main/clojure/clojure/tools/build/api.clj`).

References: `deps-edn.md`, `cli.md`, `tools.md`, `build.md`,
`troubleshooting.md`.

Out of scope: `add-lib` and the interactive workflow, REPL launch, format and
lint setup, and the JDK upgrade procedure. Done when a minimal project adds a
dependency, runs an alias, invokes a tool, and builds a jar and an uberjar
from the documented commands.

### `clojure-repl`

Owns the interactive workflow:

- Start a REPL with plain `clj` or `clj -M`, an alias with `:main-opts`, or
  `clojure.main` from `java -cp`; start a socket REPL with
  `-J-Dclojure.server.repl=...`; attach and shut down cleanly.
- Reload namespaces with `require`, `:reload`, and `:reload-all`; manage
  `user.clj`.
- Inspect with `doc`, `dir`, `source`, `apropos`, `*e`, and `tap>`.
- Add libraries with `add-lib`, `add-libs`, and `sync-deps`; treat them as
  REPL-only.
- Debug with full stack traces, `ex-data`, and a reproduction test.
- Clean up state and temporary code.

Git sources: `clojure/clojure-site` (`content/guides/repl/`,
`content/reference/repl_and_main.adoc`) and `clojure/clojure`
(`src/clj/clojure/repl.clj`, `src/clj/clojure/repl/deps.clj`,
`src/clj/clojure/tools/deps/interop.clj`).

References: `start.md`, `reload.md`, `inspect.md`, `add-lib.md`, `debug.md`.
nREPL and editor integrations are out of scope.

Done when a fresh session covers start, reload, inspect, `add-lib`, recovery
from an exception, and shutdown using only this skill.

## Phases

Each phase is independently shippable, passes `mise run check`, commits the
lockfile, and ends with a tag.

| Phase | Version | Status  | Deliverable                                  | Exit criteria                                                                                                                                                                                                                  |
| ----- | ------- | ------- | -------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1     | 0.2.2   | shipped | Multi-pin notices and check tooling          | NOTICE format and `docs:check` rules enforced; one parser shared by `bin/<skill>/diff` and the sync workflow; two-pin fixture passes; `clojure-style` still syncs; README and CONTRIBUTING describe the checks; tag published. |
| 2     | 0.3.0   | shipped | `clojure-versions` plus the style scope note | New skill passes all checks with two pins; every appendix row names its source; both dry runs replay; style still syncs; README and changelog updated; tag published.                                                          |
| 3     | 0.4.0   | shipped | Tooling split                                | Tooling reference and `cljfmt.edn` moved with the header updated; README row and `.editorconfig` sentence updated; relicense recorded; both NOTICE summaries updated; style no longer claims tool setup; tag published.        |
| 4     | 0.5.0   | shipped | `clojure-deps`                               | Dependency, alias, `invoke-tool`, and `tools.build` flows use current CLI modes; no overlap with tooling or REPL; tag published.                                                                                               |
| 5     | 0.6.0   | shipped | `clojure-repl`                               | REPL workflow owns launch, reload, inspect, `add-lib`, and debugging; all self-contained; tag published.                                                                                                                       |

Infra ships first because the first adapted skill needs two pins; versions
next because it closes the largest gap; tooling, deps, and repl follow.

Every phase that adds or changes a skill records its adapted upstreams and
licenses in the same commit. An adapted skill is not done until `docs:check`
sees its `NOTICE` blocks and root `NOTICE` section. A criterion only a human
can confirm is recorded in the changelog section with the commands run and
their output.

## Cross-cutting requirements

Every new skill follows [AGENTS.md](AGENTS.md):

- Directory name matches the frontmatter `name`.
- The description is one line, front-loads the task, and is unique across the
  package. The exact text is in [Portfolio](#portfolio).
- Body order: ground rules, workflow, rules, checklist, `Related skills` when
  the skill names another, reference map.
- Every workflow step has a completion criterion.
- Body stays under roughly 250 lines.
- One topic per reference file; every reference is linked from the map.
- No rule duplicated from another skill; a restated version fact is one line
  with the owning skill named.
- README Skills row.
- `CHANGELOG.md` entry for every user-visible change.
- `apm.lock.yaml` committed with the skill change.
- No edits to `.agents/` or `.claude/`; they are generated.
- Original skills are Apache-2.0 with no `license:` line, `NOTICE`, or
  `LICENSE`.
- Adapted skills carry a `NOTICE`, a `license:` line, a `LICENSE` when
  non-Apache, a root `NOTICE` section, and a per-skill diff and sync entry.
- Moved content keeps its provenance. The tooling prose and `cljfmt.edn` are
  original; the move commit and both `NOTICE` files record the relicense.

Repository checks:

```bash
mise run check
```

`check` runs:

- `fmt:check`: Prettier and taplo.
- `lint`: markdownlint, typos, and clj-kondo on every skill asset.
- `docs:check`: links, frontmatter name and description uniqueness, reference
  coverage, `LICENSE` for a non-Apache `license:`, README Skills row, NOTICE
  blocks and pins, changelog version, and the version in the README install
  lines.
- `apm:check`: deploy, `apm audit --ci`, and a dry-run of the release bundle.

Markdown: prose wraps at 80 columns; tables and code blocks are exempt. Use
two-space indentation, LF, a final newline, and no trailing whitespace. Run
`mise run fmt` before `check`.

## Release procedure

One release per phase; consumers pin tags.

1. Write the `## [<version>] - YYYY-MM-DD` section in
   [CHANGELOG.md](CHANGELOG.md), including the install line and any manual
   verification with its commands and output.
2. Commit the phase files so the tree is clean.
3. Run `mise run release <version>`. It updates `apm.yml` and the README
   install lines, runs the checks, commits the release files, and tags.
4. Run `mise run publish`.
5. Verify the GitHub release notes, bundle contents, and `.sha256`.

## Risks

| Risk                                        | Mitigation                                                                                               |
| ------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| The style skill drifts from its pin         | Keep `clojure-style` baseline; put version deltas in `clojure-versions`; sync guide changes.             |
| `clojure-versions` becomes a monolith       | Matrix in `versions.md`; one reference per version line; short body; route detail out.                   |
| Adapted prose loses its license             | Record the source first; treat close paraphrase as adapted; `docs:check` enforces the block and license. |
| Moved notes are relicensed without a record | Record the relicense and pre-move tags in the move commit and both `NOTICE` files.                       |
| Multi-pin tooling drifts from the workflow  | One parser for diff and sync; a two-pin fixture in phase 1.                                              |
| `clojure-site` churn makes sync noisy       | Pin the revision; filter to cited paths and named posts.                                                 |
| Package license falls out of sync           | Update `apm.yml`, README badge and section, root `NOTICE`, and `AGENTS.md` in one commit.                |
| Alpha syntax leaks into stable projects     | Gate every form; mark 1.13 provisional; re-verify with each alpha.                                       |
| Version references grow without bound       | One reference per version line; a new release gets a new file and a matrix row.                          |
| Tool flags and versions drift               | Cite minimum versions; verify with `--help`; avoid version-specific flags in examples.                   |
| Stale version facts                         | Re-read the release notes on every Clojure release; cite the release post.                               |
| Large review surface                        | One phase per release with its own checks, changelog section, and tag.                                   |

## Appendix: version-gated features

| Feature                                                                             | Since          | Status            | Source       |
| ----------------------------------------------------------------------------------- | -------------- | ----------------- | ------------ |
| `clojure.math`, `update-keys`, `update-vals`, `:as-alias`, `parse-*`, `random-uuid` | 1.11.0         | stable            | `changes.md` |
| Qualified methods, method values, `:param-tags`, array class symbols                | 1.12.0         | stable            | `changes.md` |
| Functional interface conversion, `IDeref` as `Supplier`, stream helpers             | 1.12.0         | stable            | `changes.md` |
| `clojure.java.process`                                                              | 1.12.0         | stable            | `changes.md` |
| `partitionv`, `partitionv-all`, `splitv-at`                                         | 1.12.0         | stable            | `changes.md` |
| Function serialization disabled by default                                          | 1.12.7         | stable            | 1.12.7 post  |
| `:keys!`, `:syms!`, `:strs!`, `&` keys                                              | 1.13.0-alpha1  | alpha             | alpha1 post  |
| `:select`                                                                           | 1.13.0-alpha3  | alpha             | alpha3 post  |
| `some-vals`                                                                         | 1.13.0-alpha4  | alpha             | alpha4 post  |
| Java 17 runtime and bytecode baseline                                               | 1.13.0-alpha5  | alpha             | alpha5 post  |
| `:all`                                                                              | 1.13.0-alpha6  | alpha             | alpha6 post  |
| `:missing`, `:excess`, `tap->`, `transform-keys`                                    | 1.13.0-alpha7  | alpha             | alpha7 post  |
| `merge-deep`, `merge-deep-with`, `ExceptionInfo` auto-import                        | 1.13.0-alpha8  | alpha             | alpha8 post  |
| `selector`                                                                          | 1.13.0-alpha8  | alpha             | alpha8 post  |
| `:defaults`                                                                         | 1.13.0-alpha4  | removed in alpha9 | alpha9 post  |
| `:req!`                                                                             | 1.13.0-alpha10 | alpha             | alpha10 post |

`Source` names the release note read for the row; the URLs are in
[Sources](#sources). The matrix in `versions.md` is the user-facing record;
this table records the sources it is built from.

`ExceptionInfo` auto-import and Java 17 are migration concerns for
`clojure-versions`; the table records the version, not the procedure.

## Sources

- Clojure release notes: <https://clojure.org/news/>
- Clojure site source: <https://github.com/clojure/clojure-site>
- Clojure source and changes: <https://github.com/clojure/clojure>,
  <https://github.com/clojure/clojure/blob/master/changes.md>
- Clojure 1.12.0: <https://clojure.org/news/2024/09/05/clojure-1-12-0>
- Clojure 1.12.7: <https://clojure.org/news/2026/11/18/clojure-1-12-7>
- Clojure 1.13 alphas: <https://clojure.org/news/2026/07/02/clojure-1-13-alpha1>
  through <https://clojure.org/news/2026/10/27/clojure-1-13-alpha11>.
- Java interop: <https://clojure.org/reference/java_interop>
- Destructuring: <https://clojure.org/guides/destructuring>
- Special forms: <https://clojure.org/reference/special_forms>
- deps and CLI: <https://clojure.org/guides/deps_and_cli>,
  <https://clojure.org/reference/clojure_cli>,
  <https://clojure.org/reference/deps_edn>
- REPL and main: <https://clojure.org/reference/repl_and_main>
- Tools build: <https://clojure.org/guides/tools_build>
- tools.deps: <https://github.com/clojure/tools.deps>
- tools.build: <https://github.com/clojure/tools.build>
- cljfmt: <https://github.com/weavejester/cljfmt>
- clj-kondo: <https://github.com/clj-kondo/clj-kondo>
- clojure-lsp: <https://github.com/clojure-lsp/clojure-lsp>,
  <https://clojure-lsp.io>
- EditorConfig: <https://editorconfig.org>
