# Upgrading a project

The ordered procedure for a Clojure version bump, with the exact commands a
reader can replay. Two runs are worked through end to end: 1.11 to 1.12.8 and
1.12.8 to the current 1.13 alpha.

## Order

1. Record the starting point.
2. Choose the target and read its notes.
3. Bump the declaration and resolve dependencies.
4. Compile and run the test suite.
5. Fix what broke, one cause per commit.
6. Update CI, Docker, and the tooling that reads the version.
7. Verify, then keep a rollback point.

Do not combine a JDK bump with a Clojure bump; when both are needed, land the
JDK first (see [java-baseline.md](java-baseline.md)) and re-run the tests.

## 1. Record the starting point

```bash
git status --short                 # must be clean
clojure -M -e '*clojure-version*'
clojure -Stree | grep 'org.clojure/clojure '
java -version
```

Done when the current Clojure version, the JDK, and a clean tree are recorded.
Commit nothing here; this is the baseline to compare against.

## 2. Choose the target and read its notes

- Patch within the line: read the patch entry in the upstream `changes.md`
  (revision in [NOTICE.md](../NOTICE.md)). 1.12.7 disabled function
  serialization; 1.12.8 replaced that with deserialization control, so read
  [serialization.md](serialization.md) before taking either.
- 1.11 to 1.12: read the 1.12.0 features and the fixes that change behavior
  (`empty?`, var interning).
- 1.12 to 1.13: read every alpha post from the one the project follows to the
  newest, plus the Java 17 note in [java-baseline.md](java-baseline.md).

Done when the target version, the alpha qualifier if any, and the notes read
are written down.

## 3. Bump and resolve

Change the version in one place: the build file's Clojure coordinate.

```clojure
;; deps.edn
{:deps {org.clojure/clojure {:mvn/version "1.12.8"}}}
```

```bash
clojure -Stree | grep 'org.clojure/clojure '           # org.clojure/clojure 1.12.8
clojure -Spath | tr ':' '\n' | grep 'org/clojure/clojure/'
```

For a one-off check without touching the project, override the coordinate:

```bash
clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.13.0-alpha12"}}}' \
  -M -e '*clojure-version*'
```

Done when `-Stree` and `-Spath` both show the target version.

## 4. Compile and test

```bash
clojure -M:test          # or the project's test alias
clojure -M -e '(compile (quote your.main))'   # writes classes/ by default
```

Run the whole suite. A minor bump changes runtime behavior even when the
syntax is unchanged, so a smoke test is not enough. `compile` writes `.class`
files into `*compile-path*` (`classes/` by default); clean that directory
before packaging.

Done when every namespace compiles and the suite passes, or every failure has
a recorded cause.

## 5. Fix the breakages

Apply one cause per commit and cite the release note. The known ones:

- `empty?` on a `counted?` collection returns a value in 1.12 where 1.11
  threw; code that caught that exception or branched on it now takes the other
  path.
- Interning a var over an existing var warns in 1.12. Unmap first or rename.
- 1.12.8 allows function serialization and gates deserialization behind
  `*deserialize-code*` (default false); 1.12.7's write-side block is gone. See
  [serialization.md](serialization.md).
- 1.13 imports `clojure.lang.ExceptionInfo` by default, so an explicit
  `:import` is redundant, not required.
- 1.13 needs Java 17 at runtime; a Java 8 or 11 image fails at startup before
  any test runs.

Done when the suite passes with no new warning and each change is attributable
to a release note.

## 6. Update the surrounding tooling

- CI image and JDK: `actions/setup-java`, the Docker base image, and any
  `jvm-opts` that name a JDK.
- `clj-kondo` and `clojure-lsp`: rerun them after the bump and clear a stale
  cache if analysis disagrees with the compiler.
- Test runner aliases in `deps.edn`, and `project.clj` or `pom.xml` when the
  project still declares the version there.
- Dockerfile `FROM` and any bytecode target in the build.

Done when a clean checkout builds in CI on the new version.

## 7. Verify and keep a rollback point

Re-run the step-1 commands against the new tree and compare:

```bash
clojure -M -e '*clojure-version*'
clojure -Stree | grep 'org.clojure/clojure '
java -version
```

Keep the bump as its own commit (`deps: bump Clojure to 1.12.8`) so a revert
restores the previous version without touching the fixes. For a scratch check
where a revert is too slow, the `-Sdeps` override above pins the old version
for one command.

Done when the three commands show the target and the bump commit reverts
cleanly.

## Worked run: 1.11.1 to 1.12.8

```bash
$ clojure -M -e '*clojure-version*'
{:major 1, :minor 11, :incremental 1, :qualifier nil}
$ clojure -Stree | grep 'org.clojure/clojure '
org.clojure/clojure 1.11.1
```

After editing `deps.edn` to `1.12.8`:

```bash
$ clojure -Stree | grep 'org.clojure/clojure '
org.clojure/clojure 1.12.8
$ clojure -M -e '(empty? (reify clojure.lang.Counted (count [_] 0)))'
true
```

The last command throws `Don't know how to create ISeq from: ...` on 1.11.1
and returns `true` on 1.12.8: that is the `empty?` change in one line.

## Worked run: 1.12.8 to 1.13.0-alpha12

```bash
$ clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.13.0-alpha12"}}}' \
    -M -e '*clojure-version*'
{:major 1, :minor 13, :incremental 0, :qualifier "alpha12"}
$ java -version
openjdk version "21.0.13.1" 2026-11-17 LTS
```

With Java 17 or newer confirmed, run the suite through the override until the
project is ready to pin the alpha:

```bash
clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.13.0-alpha12"}}}' -M:test
```

An alpha is not a target for production on its own: pin it only behind a team
decision, and re-run this section for every new alpha.
