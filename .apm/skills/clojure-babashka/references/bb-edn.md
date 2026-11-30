# `bb.edn`

The project file: `:paths`, `:deps`, `:pods`, the minimum runtime, and how
Babashka discovers and merges the config. Task maps are in [tasks.md](tasks.md);
JVM dependencies and publishing are in `clojure-deps`.

## Ground rules

- **`bb.edn` is for running, `deps.edn` is for publishing.** A library other
  projects consume declares its deps in `deps.edn`; a script or tool declares
  what `bb` needs in `bb.edn`.
- **Only pure Clojure in `:deps`.** The GraalVM classpath is closed, so a Java
  library cannot be added at runtime. Use a pod for native code.
- **Paths are relative to `bb.edn`.** Do not resolve them against the caller's
  working directory; `--deps-root` changes that root deliberately.
- **A missing namespace is a dependency, not a classpath guess.** Declare the
  artifact in `:deps` or ship the source under `:paths`; do not assemble a
  classpath by hand.
- **Pin the runtime when the project uses a new feature.** `:min-bb-version` is
  the warning line, not a lockfile.
- **Keep the config discoverable.** A script can carry its own `bb.edn`; a
  project keeps one at the root, and the CI command names it.

## Shape

```clojure
{:paths ["src" "test" "bb"]
 :deps {medley/medley {:mvn/version "1.3.0"}}
 :pods {org.babashka/go-sqlite3 {:version "0.2.3"}}
 :min-bb-version "1.0.0"
 :tasks
 {:test {:doc "Run the test suite"
         :task ((requiring-resolve 'test-runner/-main))}}}
```

Only the keys the project uses belong here. `:deps-resolver :jvm` is a separate
choice, described below.

## `:paths`

`:paths` is a vector of source roots added to the classpath in order. Put
application source, test source, and any `bb/` helper namespace root here:

```clojure
{:paths ["src" "test" "bb"]}
```

- `bb` reads `:paths` and `:deps` only when neither `--classpath` nor
  `BABASHKA_CLASSPATH` supplies a classpath.
- A namespace `my.tool` lives at `my/tool.clj` under one of the roots; hyphens
  in the namespace become underscores in the file name.
- `--classpath` overrides the config completely; use it for an experiment, not
  as the project setup.

## `:deps`

`:deps` takes the same coordinates as `deps.edn`, limited to pure Clojure:

```clojure
{:deps {medley/medley {:mvn/version "1.3.0"}
        my/helper {:git/url "https://github.com/me/helper"
                   :git/sha "0123456789abcdef0123456789abcdef01234567"}}}
```

- Maven, git, and `:local/root` coordinates work. Pin a git dep by `:git/sha`
  or tag; a moving branch is not a version.
- To reuse a project's `deps.edn` from `bb.edn`, depend on the project as a
  local root under a unique name:

  ```clojure
  {:deps {my-org/my-project {:local/root "."}}}
  ```

  Only the pure Clojure part of that project is usable; Java libraries in its
  graph still cannot load.

- Dependencies in `bb.edn` are local to this project and are never shared with
  another project. A library meant for reuse belongs in `deps.edn`.
- `bb print-deps --format deps` shows the merged result, including the built-in
  libraries.

### Resolution

- By default Babashka resolves dependencies without a Java installation. Set
  `:deps-resolver :jvm` in `bb.edn` or `BABASHKA_DEPS_RESOLVER=jvm` in the
  environment to resolve with `java`.
- The default resolver does not support S3 repositories; switch to the JVM
  resolver for those.
- `-Sdeps EDN` adds a deps map as the last source; `-Sforce` recomputes the
  classpath instead of using the cache.

## `:pods`

Pods are native or JVM-only programs exposed as Clojure namespaces:

```clojure
{:pods {org.babashka/go-sqlite3 {:version "0.2.3"}}}
```

A pod declared here is loaded when its `pod.*` namespace is required; no
`load-pod` call is needed. See [pods.md](pods.md) for the registry, the
namespace naming, and the startup cost.

## `:min-bb-version`

```clojure
{:min-bb-version "1.0.0"}
```

An older binary prints a warning and continues; this is a warning, not a hard
gate. Set the oldest version that actually provides every flag and namespace
the project uses. Check the running binary with `bb version` and its features
with `bb describe`.

## Discovery and merge order

- The default config is the `bb.edn` adjacent to the invoked file (since
  1.3.177), otherwise `bb.edn` in the current directory.
- `--config FILE` replaces the default. Relative paths inside the config are
  resolved against that file.
- `--deps-root DIR` treats `DIR` as the root for relative paths in the config.
- `--classpath CP` overrides the classpath; `BABASHKA_CLASSPATH` is the
  fallback when `--classpath` is absent.
- `-Sdeps EDN` is merged last, so it can add or override a dependency for one
  run; `-Sforce` ignores the classpath cache.

`bb` does not write a lockfile. The resolved artifacts live in the Maven and
git caches; commit the coordinates, not a generated classpath.

## EDN syntax

`bb.edn` is EDN, not a Clojure source file. Inside `:tasks` and other values:

- no `#(...)`: use `(fn [x] ...)`;
- no `@x`: use `(deref x)`;
- no `#"..."`: use `(re-pattern "...")`;
- quote with `(quote ...)`, not `'...`;
- use the `:requires` key instead of calling `require` in an expression.

```clojure
{:tasks
 {:requires ([babashka.fs :as fs])
  clean {:task (fs/delete-tree "target")}}}
```

The task names and the values they evaluate are covered in [tasks.md](tasks.md).
