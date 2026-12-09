# Verifying a version claim

A gate is a claim about the compiler. Prove it with the version the project
runs, not with a page that may lag.

## Commands

| Question                                      | Command                                                                                                    |
| --------------------------------------------- | ---------------------------------------------------------------------------------------------------------- |
| Which Clojure does this project run?          | `clojure -M -e '*clojure-version*'`                                                                        |
| Which CLI build is installed?                 | `clojure -Sdescribe`                                                                                       |
| Which version did dependency resolution pick? | `clojure -Stree \| grep 'org.clojure/clojure '`                                                            |
| Where is the Clojure jar?                     | `clojure -Spath \| tr ':' '\n' \| grep org/clojure/clojure/`                                               |
| What does a scratch JVM say?                  | `clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.13.0-alpha12"}}}' -M -e '*clojure-version*'` |
| Which JDK is running?                         | `java -version`                                                                                            |
| What bytecode did the build emit?             | `javap -verbose -cp target/classes your.main \| grep 'major version'`                                      |

`-Sdescribe` reports the installed CLI (`:version` like `1.12.7.1681`), not the
project's `org.clojure/clojure`. The two differ often: a new CLI resolves an
old project. Use `*clojure-version*` for the project and `-Sdescribe` only to
report the CLI.

## `:added` metadata

Most public vars carry the release that added them:

```clojure
(:added (meta #'update-keys))   ; "1.11"
(:added (meta #'partitionv))    ; "1.12"
(:added (meta #'merge-deep))    ; "1.13"
```

`nil` means the var predates the convention or does not exist. Metadata is
evidence for the var, not for a syntax change: a new reader form, a
destructuring directive, or a compiler behavior has no var to inspect.

## Scratch check

Pin the version on the command line so the project stays untouched:

```bash
clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.12.8"}}}' \
  -M -e '(println (mapv String/.toUpperCase ["a"]))'
```

Run the same expression against the older version and compare. For a form that
fails to compile, the compiler error is the evidence, and it usually names the
reason:

```text
Error - param-tags [java.lang.String int] insufficient to resolve method
substring in class java.lang.String
```

## Reading the source

Order of authority:

1. The upstream `changes.md` at the revision pinned in
   [NOTICE.md](../NOTICE.md), for 1.11.0 through 1.12.8.
2. The release post for a patch or an alpha, which `changes.md` may not cover
   yet.
3. The reference page on the Clojure site, which can lag: the destructuring
   guide at the pinned revision still shows `:defaults`, removed two alphas
   earlier.

Quote the release, not the page, when they disagree, and fix the matrix row.

## What counts as proof

- A command and its output, pasted next to the claim.
- A compiler error that rejects the form on the older version.
- A matrix row whose `Source` names the change log entry or post read.

Not proof: memory, a blog post, a model's answer, or a page with no version
marker.
