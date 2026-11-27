# Adding a library at the REPL

`add-lib`, `add-libs`, and `sync-deps` in a running Clojure 1.12+ REPL.
Persistent dependencies are in `clojure-deps`; the version gate is in
`clojure-versions`.

## Ground rules

- **REPL only.** All three functions check `*repl*` and throw
  `"add-libs is only available at the REPL"` in a script or `-e` run. They
  are interactive tools, not a replacement for `deps.edn`.
- **An added lib is not persisted.** It lives in this JVM. Put the coordinate
  in `deps.edn` before the source depends on it, and restart.
- **Adding never updates.** Libs already on the classpath are skipped, so
  `add-lib` cannot change a version. Restart for that.
- **Resolve a set together.** `add-libs` resolves all requested libs in one
  pass, like one `:deps` map. Separate `add-lib` calls can pick versions that
  do not co-exist.
- **Pin the coordinate.** Without one, the newest Maven version or git tag is
  chosen, which is not reproducible.
- **The CLI does the work.** Resolution runs `clojure -T:deps` in a child
  process; the `clojure` command must be on `PATH`, at CLI 1.11.1.1347 or
  newer, with the project's repositories available.

## The three functions

```clojure
(require '[clojure.repl.deps :refer [add-lib add-libs sync-deps]])

(add-lib 'org.clojure/data.json {:mvn/version "2.5.2"})
;; => [org.clojure/data.json]

(add-lib 'org.clojure/data.csv)
;; => [org.clojure/data.csv]   ; newest Maven version

(add-libs {'org.clojure/data.json {:mvn/version "2.5.2"}
           'org.clojure/data.csv {:mvn/version "1.1.1"}})
;; => [org.clojure/data.csv org.clojure/data.json]

(sync-deps :aliases [:dev])
;; => libs from deps.edn that were missing from the classpath
```

| Function    | Argument                | Adds                                    |
| ----------- | ----------------------- | --------------------------------------- |
| `add-lib`   | lib and optional coord  | that lib and its transitive deps        |
| `add-libs`  | map of lib to coord     | the set, resolved together              |
| `sync-deps` | `:aliases` keyword args | libs in `deps.edn` not on the classpath |

`add-lib` without a coordinate asks the CLI for the newest version of the
lib. `sync-deps` reads the basis for the listed aliases and adds only the
libs absent from the classpath; with no aliases it uses the project basis.

## After adding

The classloader has the new paths, but the namespaces are not required yet:

```clojure
(add-lib 'org.clojure/data.json {:mvn/version "2.5.2"})
(require '[clojure.data.json :as json])
(json/write-str {:a 1})
;; => "{\"a\":1}"
```

- The basis is updated, so the lib appears in `(:libs (clojure.java.basis/current-basis))`
  and in tools that read it.
- Root `data_readers.clj` entries are reloaded, so a reader from the new lib
  is available after the add.
- A lib already on the classpath returns `nil` and is not downloaded again.
- The JVM's `DynamicClassLoader` is required; a launcher that replaced the
  context classloader fails with `"Context classloader is not a
DynamicClassLoader"`.

## Make it permanent

The moment project code uses the lib, the session is no longer the source of
truth. Add the coordinate to `deps.edn`, restart, and confirm the classpath:

```clojure
;; deps.edn
{:deps {org.clojure/data.json {:mvn/version "2.5.2"}}}
```

```bash
clojure -Stree | grep data.json
clojure -M -e "(require 'clojure.data.json)"
```

The file format, alias placement, and `-Stree` are in `clojure-deps`.

## Limits

- **No removal.** A lib cannot be removed from a running classpath; the
  classloader only grows.
- **No in-place upgrade.** A newer version of a loaded lib is ignored until
  restart.
- **Not for builds or CI.** The functions require a REPL, which CI does not
  have. Declare every lib in `deps.edn` for anything that must replay.
- **Not a dependency solver for production.** Use it to try a lib; let
  `deps.edn` and `-Stree` decide what ships.

## Rules

- **Require after adding.** `add-lib` adds paths, not namespaces.
- **One `add-libs` call for a related set.** Separate calls resolve
  independently and can disagree on a shared transitive dep.
- **Use an explicit coordinate.** An unpinned `add-lib` is fine for a quick
  look, not for a decision; pin it before you rely on the result.
- **Record before you code.** Move the coordinate into `deps.edn` in the same
  change that starts using the namespace.
- **Do not use it before 1.12.** The functions require Clojure 1.12 or newer;
  the gate and the release facts are in `clojure-versions`.
