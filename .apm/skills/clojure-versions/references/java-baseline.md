# Java baseline

The JDK a Clojure release needs, how to check it, and what else moves when the
baseline moves.

## What each release needs

| Clojure        | Runs on           | Emits bytecode for | Status |
| -------------- | ----------------- | ------------------ | ------ |
| 1.11.x         | Java 8 and newer  | Java 8             | stable |
| 1.12.x         | Java 8 and newer  | Java 8             | stable |
| 1.13.0-alpha12 | Java 17 and newer | Java 17            | alpha  |

The 1.12.0 notes mark Java 8 as its last baseline: 1.12 still produces Java 8
bytecode, and 1.13 raises both the runtime and the bytecode to Java 17. The
1.13 alphas also stop using the Java security manager and add new
`java.lang` classes to the default imports.

## Check before a bump

```bash
java -version
clojure -M -e '(System/getProperty "java.version")'
```

Both must report the same runtime. A CI image is the usual mismatch: the
developer's JDK is new while the pipeline still runs an old one, so the bump
passes locally and fails on the first pipeline run.

For the bytecode a build produced:

```bash
javap -verbose -cp target/classes your.main | grep 'major version'
```

Java 8 is major version 52, Java 17 is 61, Java 21 is 65.

## Land the JDK first

A Clojure bump and a JDK bump in one commit cannot be bisected. Move the JDK
while the old Clojure still runs, prove the suite, then bump Clojure.

With 1.13 this order is mandatory: the JVM rejects the Java 17 class files on
Java 11, so the failing step would not even reach the tests.

## What else moves

- CI: the `actions/setup-java` version, the container image, and the job's JDK
  matrix.
- Docker: the `FROM` image and any `--release` or `-target` flag in the build.
- Build plugins and code generators that emit or read bytecode, including ASM
  users and `gen-class` output.
- The `-jvm-opts` or `JAVA_TOOL_OPTIONS` that names a JDK-specific flag.
- Local tooling: restart `clojure-lsp` so it re-reads the classpath, and
  rerun `clj-kondo` with the new JDK.

Done when a clean checkout builds and tests in CI on the new JDK.

## Rollback

Keep the JDK change separate from the Clojure change. Reverting the JDK commit
restores the previous image without touching the version bump; a single
combined commit leaves no way to tell which change broke the build.
