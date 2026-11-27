---
name: clojure-versions
description: Clojure version features and upgrades — use when a project targets 1.12+, code may use 1.13 destructuring or another version-gated form, or a Clojure or JDK version bump is planned.
license: EPL-1.0
---

# Clojure Versions

Owns the Clojure version story: which form needs which release, what a release
changed, and how to move a project between versions. The text is adapted from
the Clojure site and the Clojure change log under EPL 1.0; see
[NOTICE](NOTICE).

## Ground rules

- **Establish the version before judging a form.** A form is correct only
  against the project's target release. Read the version from the project, not
  from memory.
- **Alpha is provisional.** The newest line, 1.13, is `1.13.0-alpha11`. Its
  syntax changes between alphas: `:defaults` shipped in alpha4 and was removed
  in alpha9. Present 1.13 forms as provisional unless the project already runs
  an alpha.
- **The release notes are the source.** `changes.md` and the release posts
  named in [versions.md](references/versions.md) outrank this skill. When they
  disagree with a row, fix the row.
- **One gate per form.** Name the first release that has a form, and never
  move 1.13 syntax into a project on 1.12.
- **Keep the scope.** Baseline interop, type hints, `import`, and `doto` are
  in `clojure-style`; this skill covers the deltas since 1.11.

## Workflow

### 1. Establish the versions

Record six facts: current Clojure version, target version, JDK, build tool,
test runner, and linter.

```bash
clojure -M -e '*clojure-version*'   # runtime version of this project
clojure -Sdescribe                  # CLI build, not the project's Clojure
clojure -Stree | head -1            # version resolved from deps.edn
java -version                       # JDK that runs it
```

The build file (`deps.edn`, `project.clj`, `build.sbt`, `pom.xml`) declares
the version; CI images and Dockerfiles are where it goes stale.

Done when all six facts are written down and the target differs from the
current version only on purpose.

### 2A. Gate a form while writing or reviewing

Find the row in [versions.md](references/versions.md). Record the first
release, the status, and the source. When the row is missing, search
`changes.md` and the release posts before answering, and add the row.

Done when every form in the change has a gate and a source, or is stable
before 1.11 and needs none.

### 2B. Plan an upgrade

Inventory the project: dependencies, aliases, CI, Docker, clj-kondo config,
plugins, and reflection warnings. Then follow [migration.md](references/migration.md)
for the ordered steps.

Done when each step has a verification command and a rollback point.

### 3. Migrate, verify, or report

Run the steps in order: bump, resolve, compile, test, fix, update CI and
tooling. Put each gate next to the code it applies to.

Done when the project builds and its tests pass on the target version, and the
report names the release each new form needs.

## Version map

| Release        | Added                                                                                              | Read                                                                                                                   |
| -------------- | -------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| 1.11.0         | `clojure.math`, `update-keys`, `update-vals`, `:as-alias`, `parse-*`, `random-uuid`, `iteration`   | [versions.md](references/versions.md)                                                                                  |
| 1.12.0         | qualified methods and method values, `:param-tags`, array classes, functional interfaces, streams  | [interop-1-12.md](references/interop-1-12.md)                                                                          |
| 1.12.7         | function serialization disabled by default                                                         | [serialization.md](references/serialization.md)                                                                        |
| 1.13.0-alpha11 | checked destructuring, `:select`, `:all`, `:missing`, `:excess`, `:req!`, `selector`, new core fns | [destructuring-1-13.md](references/destructuring-1-13.md), [core-additions-1-13.md](references/core-additions-1-13.md) |

## Rules

- **State the gate inline.** Write "use `some-vals` (1.13)", not "use
  `some-vals`".
- **Name the alpha.** Write `1.13.0-alpha11` until 1.13.0 ships; a bare "1.13"
  hides that the syntax can still move.
- **Patches add no syntax.** 1.12.1 through 1.12.7 fix behavior; only 1.12.7
  changes a default, and that change is security-relevant.
- **`empty?` on counted collections.** 1.12 makes `empty?` work on any
  `counted?` collection; on 1.11 it throws for a collection that is not
  seqable. The idiom itself belongs to `clojure-style`.
- **JDK before Clojure.** 1.13 requires Java 17 at runtime and emits Java 17
  bytecode; confirm both before a bump. See
  [java-baseline.md](references/java-baseline.md).
- **Verify in a scratch REPL.** Try the form against the exact version with
  `-Sdeps` before teaching it. See [verification.md](references/verification.md).

## Checklist

- [ ] Current version, target version, JDK, build tool, test runner, and linter
      recorded.
- [ ] Every new form has a first release and a status.
- [ ] No alpha form presented as stable; no 1.13 form in a 1.12 project.
- [ ] `clojure.math` and `parse-*` not proposed below 1.11.
- [ ] Qualified methods and method values not proposed below 1.12.
- [ ] Checked destructuring and `selector` marked 1.13 alpha.
- [ ] `:defaults` not taught; `transform-keys` attributed to `clojure.walk`.
- [ ] Java 17 baseline and the serialization default checked when they apply.
- [ ] Migration has a verification command and a rollback per step.

## Related skills

- `clojure-style` — layout, naming, baseline interop, and idiom rules that
  hold on every supported release.

## References

| File                                                        | Read when                                                         |
| ----------------------------------------------------------- | ----------------------------------------------------------------- |
| [versions.md](references/versions.md)                       | gating a form, reading the matrix, checking a release             |
| [interop-1-12.md](references/interop-1-12.md)               | qualified methods, method values, `:param-tags`, streams, process |
| [destructuring-1-13.md](references/destructuring-1-13.md)   | checked keys, `:select`, `:all`, `:missing`, `:excess`, `:req!`   |
| [core-additions-1-13.md](references/core-additions-1-13.md) | `some-vals`, `merge-deep`, `tap->`, `req!`, `transform-keys`      |
| [migration.md](references/migration.md)                     | planning or running a version bump                                |
| [java-baseline.md](references/java-baseline.md)             | JDK version, bytecode target, CI images, Docker                   |
| [serialization.md](references/serialization.md)             | 1.12.7, function serialization, GHSA-x4c4-68gp-vrhc               |
| [verification.md](references/verification.md)               | proving a version or a gate with a command                        |
