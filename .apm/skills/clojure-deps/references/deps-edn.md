# deps.edn reference

The `deps.edn` file format: paths, coordinates, aliases, and procurer
settings. How the CLI merges these sources and which mode reads which key is
in [cli.md](cli.md).

## Ground rules

- **Use only the documented top-level keys.** `:paths`, `:deps`, `:aliases`,
  `:mvn/repos`, `:mvn/local-repo`, `:deps/prep-lib`, and `:tools/usage`.
  Anything else goes in a namespaced alias, where a tool can find it.
- **One coordinate type per lib.** Do not mix `:mvn/version` with `:git/sha`,
  and do not add a version key the procurer does not read.
- **Pin, do not float.** A Maven version is exact; a git branch, `RELEASE`, or
  `LATEST` is not a pin. A git sha without a tag is all 40 characters.
- **Keep paths local.** `:paths` entries are relative to the project root and
  point inside it. A sibling project is a `:local/root` dep.
- **Do not mix build tools.** If the project uses Leiningen or Boot, take
  commands from its files; a `deps.edn` added beside them is not a migration.

## Paths

```clojure
{:paths ["src" "resources"]}
```

Paths are relative strings or keywords that name a path vector in
`:aliases`. They are added to the start of the classpath in declaration order.
Alias `:extra-paths` go before them. Paths outside the project root warn and
are deprecated.

```clojure
{:paths [:clj-paths :resource-paths]
 :aliases
 {:clj-paths ["src/clj" "src/cljc"]
  :resource-paths ["resources"]}}
```

## Coordinates

| Source | Coordinate                                         |
| ------ | -------------------------------------------------- |
| Maven  | `group/artifact {:mvn/version "1.2.3"}`            |
| Maven  | `group/artifact$classifier {:mvn/version "1.2.3"}` |
| Git    | `lib/name {:git/tag "v1.2.3" :git/sha "abc1234"}`  |
| Git    | `lib/name {:git/url "…" :git/sha "<40-hex>"}`      |
| Local  | `my/lib {:local/root "../my-lib"}`                 |
| Local  | `my/driver {:local/root "libs/driver.jar"}`        |

Maven artifacts come from Maven Central or Clojars by default. Only jar
artifacts are supported. A top-level version wins over every transitive
version; otherwise the newest selected version wins.

Git URLs are inferred from these lib prefixes, and `:git/url` overrides the
inference:

| Lib prefix                 | URL                                     |
| -------------------------- | --------------------------------------- |
| `io.github.ORG/PROJECT`    | `https://github.com/ORG/PROJECT.git`    |
| `com.github.ORG/PROJECT`   | `https://github.com/ORG/PROJECT.git`    |
| `io.gitlab.ORG/PROJECT`    | `https://gitlab.com/ORG/PROJECT.git`    |
| `io.bitbucket.ORG/PROJECT` | `https://bitbucket.org/ORG/PROJECT.git` |
| `ht.sr.ORG/PROJECT`        | `https://git.sr.ht/~ORG/PROJECT`        |
| `org.codeberg.ORG/PROJECT` | `https://codeberg.org/ORG/PROJECT.git`  |

`com.gitlab.*`, `org.bitbucket.*`, `com.beanstalkapp.*`, and
`page.codeberg.*` follow the same pattern. For any other host, set
`:git/url`.

Local coordinates point at a directory with `deps.edn` or `pom.xml`, or at a
jar. A jar with a pom inside supplies its transitive deps.

## Shared coordinate attributes

- `:exclusions [lib …]` drops transitive libs from this dep only.
- `:deps/root "sub/dir"` selects the manifest directory inside a git or local
  dep, for monorepos.
- `:deps/manifest :deps` or `:pom` overrides manifest detection; `deps.edn`
  wins when both exist.

## Aliases

An alias is a keyword that names a map. The CLI reads the arg-map keys below;
a tool may read its own namespaced keys from the same alias.

| Key                        | Effect                             | Merge           |
| -------------------------- | ---------------------------------- | --------------- |
| `:extra-deps`              | add libs to the project deps       | merge           |
| `:override-deps`           | replace a selected version         | merge           |
| `:default-deps`            | version to use when a dep has none | merge           |
| `:extra-paths`             | prepend paths                      | concatenate     |
| `:classpath-overrides`     | replace a lib with a path          | merge           |
| `:deps`, `:replace-deps`   | replace the project deps           | merge           |
| `:paths`, `:replace-paths` | replace the project paths          | concatenate     |
| `:jvm-opts`                | JVM options for the run            | concatenate     |
| `:main-opts`               | arguments to `clojure.main` (`-M`) | last wins       |
| `:exec-fn`                 | function to run (`-X`)             | last wins       |
| `:exec-args`               | base argument map (`-X`, `-T`)     | merge, then CLI |
| `:ns-default`              | namespace for unqualified symbols  | last wins       |
| `:ns-aliases`              | alias symbol to namespace map      | merge           |

Rules:

- `:extra-deps` adds; `:override-deps` replaces a version chosen by
  resolution; `:default-deps` fills a missing coordinate. Use the narrowest
  one that expresses the intent.
- `:deps` and `:replace-deps` are synonyms, as are `:paths` and
  `:replace-paths`. They replace the project values, which is what a `-T`
  tool alias needs.
- `:main-opts` is replaced, not accumulated. A second alias with `:main-opts`
  drops the first one's; command-line args after `-M` append to the winner.
- `:exec-args` merge across aliases and are then overridden by key paths and
  the trailing map on the command line.
- `:jvm-opts` accumulate in command-line order. `-J` options come last.

```clojure
{:paths ["src"]
 :deps {org.clojure/clojure {:mvn/version "1.12.7"}}

 :aliases
 {:test {:extra-paths ["test"]
         :extra-deps {io.github.cognitect-labs/test-runner
                      {:git/tag "v0.5.1" :git/sha "dfb30dd"}}
         :exec-fn cognitect.test-runner.api/test}
  :build {:deps {io.github.clojure/tools.build {:mvn/version "0.10.14"}}
          :ns-default build}}}
```

## Repositories

`deps.edn` always reads Maven Central and Clojars first. Add private or
mirrored repositories at the top level:

```clojure
{:mvn/repos
 {"my-repo" {:url "https://repo.example.com/maven"
             :releases {:enabled true :update :daily :checksum :warn}
             :snapshots {:enabled false}}}
 :mvn/local-repo "/var/cache/m2"}
```

- The repository name must match the `<server><id>` in `~/.m2/settings.xml`
  for credentials, proxies, and custom headers.
- `:update` is `:daily`, `:always`, `:never`, or minutes as an integer.
- `:checksum` is `:warn`, `:fail`, or `:ignore`.
- Repositories declared inside dependency poms are ignored; declare every
  repository the full graph needs here.
- `http://` is refused unless `CLOJURE_CLI_ALLOW_HTTP_REPO` is set; prefer
  https.

## Prepared libs

A source lib that needs a build step declares it in its own `deps.edn`:

```clojure
{:paths ["src" "target/classes"]
 :deps/prep-lib {:ensure "target/classes"
                 :alias :build
                 :fn compile-java}}
```

The classpath fails until `clj -X:deps prep` runs `clj -T:build
compile-java` once for that lib version. Do not compile Clojure in a prep
step; that choice belongs to each application.

## Runtime basis

The basis is the merged deps environment plus `:libs`, `:classpath`, and
`:classpath-roots`, and it is available through `clojure.java.basis` from
Clojure 1.12. The gate and the compatible JDK live in `clojure-versions`.

- `:basis-config` records the sources and aliases used; `sync-deps` replays
  it.
- `:argmap` is the merged alias map.
- `:libs` maps each lib to its selected coordinate, including `:paths`.
- `:classpath` maps each entry to the lib or path that supplied it.

Read it when a build task or a runtime check must use the same deps as the
program, instead of re-parsing `deps.edn`.
