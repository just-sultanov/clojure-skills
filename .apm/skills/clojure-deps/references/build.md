# tools.build

Writing `build.clj`, composing `tools.build` tasks, and producing jars and
uberjars. `-T` semantics are in [tools.md](tools.md); coordinates and aliases
are in [deps-edn.md](deps-edn.md).

## Ground rules

- **The build is a Clojure namespace.** Keep targets as functions of one map
  in `build.clj` and invoke them with `clj -T:build <fn>`. Do not assemble the
  jar with shell commands.
- **The build alias carries its own deps.** `-T` removes the project deps, so
  the `:build` alias uses `:deps` and `:ns-default build`, not `:extra-deps`.
- **One version value.** Define it once at the top of `build.clj`, pass it to
  `write-pom` and the artifact name, and let CI override it if needed.
- **Build in `target/`.** Assemble into a class dir and write the artifact
  there; ignore the directory in git.

## Setup

```clojure
{:paths ["src" "resources"]
 :aliases
 {:build {:deps {io.github.clojure/tools.build {:mvn/version "0.10.14"}}
          :ns-default build}}}
```

`-T:build` gives the build program `.` plus the root Clojure deps plus the
`:build` alias. With `:ns-default build`, `build.clj` at the project root is
the build namespace. Pin the tools.build version the project has tested; check
the current release before choosing one.

## Library jar

```clojure
(ns build
  (:require [clojure.tools.build.api :as b]))

(def lib 'my/lib1)
(def version "0.1.0")
(def class-dir "target/classes")
(def jar-file (format "target/%s-%s.jar" (name lib) version))
(def basis (delay (b/create-basis {:project "deps.edn"})))

(defn clean [_]
  (b/delete {:path "target"}))

(defn jar [_]
  (b/write-pom {:class-dir class-dir
                :lib lib
                :version version
                :basis @basis
                :src-dirs ["src"]})
  (b/copy-dir {:src-dirs ["src" "resources"]
               :target-dir class-dir})
  (b/jar {:class-dir class-dir
          :jar-file jar-file}))
```

```bash
clj -T:build clean
clj -T:build jar
```

The jar contains the sources, resources, and `pom.xml` under
`META-INF/maven/<group>/<artifact>/`. Delay `create-basis` so that loading the
namespace does not download deps; a target that needs the basis derefs it.

## Uberjar

The main namespace needs `(:gen-class)` and a `-main`:

```clojure
(ns my.lib.main
  (:gen-class))

(defn -main [& args]
  (println "started"))
```

```clojure
(def uber-file (format "target/%s-%s-standalone.jar" (name lib) version))

(defn uber [_]
  (clean nil)
  (b/copy-dir {:src-dirs ["src" "resources"]
               :target-dir class-dir})
  (b/compile-clj {:basis @basis
                  :ns-compile '[my.lib.main]
                  :class-dir class-dir})
  (b/uber {:class-dir class-dir
           :uber-file uber-file
           :basis @basis
           :main 'my.lib.main}))
```

```bash
clj -T:build uber
java -jar target/lib1-0.1.0-standalone.jar
```

`compile-clj` compiles the named namespaces and everything they load
transitively. Add namespaces that are loaded dynamically, or the uberjar will
fail at runtime.

## Parameters

Build functions receive the map from the command line and should return it so
targets can be composed:

```clojure
(defn jar [{:keys [env] :as params}]
  (let [srcs (cond-> ["src" "resources"]
               (= env :dev) (conj "dev-resources"))]
    (b/write-pom {:class-dir class-dir
                  :lib lib
                  :version version
                  :basis @basis
                  :src-dirs ["src"]})
    (b/copy-dir {:src-dirs srcs :target-dir class-dir})
    (b/jar {:class-dir class-dir :jar-file jar-file})
    params))
```

```bash
clj -T:build jar :env :dev
clj -T:build jar :version '"1.2.3"'
```

Key paths use the same edn syntax as `-X`; quote strings.

## Version

Pick one source and keep it authoritative:

- A var in `build.clj` for a project that bumps versions by hand.
- `(format "1.2.%s" (b/git-count-revs nil))` for a monotonically increasing
  patch number from the current branch.
- A parameter from CI, e.g. the tag or `GITHUB_REF_NAME`, passed as
  `clj -T:build jar :version '"1.2.3"'`.

Write the same value into `write-pom`, the artifact filename, and any
generated source. `write-pom` accepts `:scm` and `:pom-data` when the pom
needs licenses, organization, or SCM links; the deps and repositories come
from the basis.

## Java sources

```clojure
(defn compile [_]
  (b/javac {:src-dirs ["java"]
            :class-dir class-dir
            :basis @basis
            :javac-opts ["--release" "17"]}))
```

Call `compile` from `jar`, or use the alias as a `:deps/prep-lib` `:fn` for a
source lib. Use the Java release the project targets, not the JDK running the
build.

## Tasks

| Task               | Use                                           |
| ------------------ | --------------------------------------------- |
| `b/create-basis`   | basis for deps, classpath, and pom generation |
| `b/delete`         | remove a file or directory                    |
| `b/copy-dir`       | copy sources/resources into the class dir     |
| `b/write-pom`      | write `pom.xml` from the basis                |
| `b/jar`            | package the class dir                         |
| `b/uber`           | package the class dir plus dependency jars    |
| `b/compile-clj`    | AOT-compile Clojure namespaces                |
| `b/javac`          | compile Java sources                          |
| `b/git-count-revs` | commit count for a version                    |
| `b/process`        | run an external command and capture output    |

`copy-dir` takes `:src-dirs` and `:target-dir`; `:include`, `:ignores`, and
`:replace` narrow or transform the copy. `jar` and `uber` take `:class-dir`
and the output file; `uber` also takes `:basis`, `:main`, `:exclude`, and
`:conflict-handlers` for files duplicated across dependency jars.

## CI artifact

```bash
clj -P -M:test
clj -M:test
clj -T:build clean
clj -T:build jar :version '"1.2.3"'
```

Upload `target/*.jar` (or the single artifact path) and keep the version value
in one CI variable. A build that reads the version from the working tree but
publishes under a tag produces two names for one artifact; pass the tag in.

## Rules

- **Clean before packaging.** A stale class dir ships deleted classes and old
  resources. Every packaging target starts from `clean` or a fresh class dir.
- **The pom comes from the basis.** Do not maintain a parallel dependency list
  in a hand-written pom; `write-pom` uses the resolved deps.
- **The uberjar includes what the program needs.** Compile the main namespace,
  check dynamically loaded names, and exclude only files you can name.
- **Do not commit build output.** Ignore `target/` and `classes/`; a jar in git
  is a release artifact, not a source file.
- **Keep target names stable.** CI, release notes, and the README refer to
  `clean`, `jar`, and `uber`; renaming them breaks scripts outside the repo.
