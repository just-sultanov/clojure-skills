# Built-in namespaces

A selection of the libraries compiled into the Babashka binary, the aliases in
`user`, the feature flags that vary by build, and how to override a built-in
version. Project deps are in [bb-edn.md](bb-edn.md); pods are in
[pods.md](pods.md).

## Ground rules

- **Inventory before adding.** Check this table and `bb print-deps` before a
  `:deps` entry; a built-in namespace costs no resolution and no startup
  download.
- **`bb describe` is the feature contract.** The `:feature/...` keys say which
  optional namespaces this binary has. Do not infer them from a version number
  or from another machine.
- **A built-in is a version, not "latest".** `bb print-deps` names the version
  the binary ships. Override it only when the project needs a newer fix.

## By job (a selection)

| Job                | Built-in namespace                                             | Notes                                               |
| ------------------ | -------------------------------------------------------------- | --------------------------------------------------- |
| CLI arguments      | `babashka.cli`                                                 | preferred; `clojure.tools.cli` also ships           |
| File system        | `babashka.fs`                                                  | preferred over `clojure.java.io` and `java.io.File` |
| Child processes    | `babashka.process`                                             | preferred over `clojure.java.shell`                 |
| HTTP               | `babashka.http-client`                                         | preferred over `babashka.curl` and http-kit         |
| HTTP server        | `org.httpkit.server`                                           | same httpkit feature as the client                  |
| JSON               | `cheshire.core`                                                | `clojure.data.json` also ships                      |
| YAML               | `clj-yaml.core`                                                | feature flag; needs `:feature/yaml true`            |
| EDN                | `clojure.edn`                                                  | safe reader; no eval tags                           |
| CSV                | `clojure.data.csv`                                             | feature flag                                        |
| XML                | `clojure.data.xml`                                             | feature flag                                        |
| Transit            | `cognitect.transit`                                            | typed data between Clojure processes                |
| Priority maps      | `clojure.data.priority-map`                                    | feature flag `:feature/priority-map`                |
| Pattern matching   | `clojure.core.match`                                           | feature flag `:feature/core-match`                  |
| Async              | `clojure.core.async`                                           | channels and go blocks                              |
| Testing            | `clojure.test`, `clojure.test.check`, `clojure.test.junit`     | test.check is a feature flag                        |
| Logging            | `clojure.tools.logging`, `taoensso.timbre`                     | feature flag                                        |
| HTML               | `hiccup.core`, `hiccup2.core`, `selmer.parser`                 | feature flags                                       |
| Parsing            | `rewrite-clj.*`, `edamame.core`, `nextjournal.markdown`, Jsoup | rewrite and Jsoup for code and HTML                 |
| Deps and classpath | `babashka.deps`, `babashka.classpath`                          | runtime `add-deps`, not project setup               |
| Tasks              | `babashka.tasks`                                               | `run`, `shell`, `clojure`, `current-task`, `exec`   |
| Signals and timing | `babashka.signal`, `babashka.wait`, `babashka.terminal`        | pipe signal, wait for port/path, `tty?`             |
| nREPL              | `babashka.nrepl`, `nrepl.*`                                    | server and middleware                               |
| Pod protocols      | `bencode.core`                                                 | message framing for pods and nREPL                  |
| C libraries        | `babashka.ffi`                                                 | experimental                                        |

This table is a selection, not a complete inventory. `bb print-deps` lists
every artifact in the binary, and `bb describe` lists the feature flags of the
running build.

The Clojure side also includes `clojure.core`, `clojure.core.protocols`,
`clojure.core.server`, `clojure.data`, `clojure.datafy`, `clojure.instant`,
`clojure.math`, `clojure.pprint`, `clojure.reflect`, `clojure.repl`,
`clojure.set`, `clojure.stacktrace`, `clojure.walk`, `clojure.zip`,
`clojure.java.browse`, `clojure.java.javadoc`, `clojure.java.process`,
`clojure.main`, `clojure.tools.reader`, `clojure.tools.deps`, and
`clojure.tools.build.api`.

## `user` aliases

`bb -e` and the REPL start in `user` with these aliases:

```text
async bencode csv curl deps edn fs io json set shell signal str tools.cli
transit wait xml yaml
```

- `str` is `clojure.string`, not `clojure.core/str`; `set` is `clojure.set`;
  `io` is `clojure.java.io`; `shell` is the legacy `clojure.java.shell`.
- They are convenient in a one-liner: `bb -i '(str/upper-case (first *input*))'`.
- In a file, write `(:require [clojure.string :as str])` and the other requires
  yourself. A file that assumes a `user` alias fails when loaded elsewhere.

## Feature flags

`bb describe` is the authoritative inventory:

```clojure
{:babashka/version "1.13.230"
 :feature/csv true
 :feature/yaml true
 :feature/test-check true
 :feature/sqlite false
 :feature/spec-alpha false}
```

- The exact set depends on how the binary was built; the release binary enables
  most optional libraries, but JDBC, SQLite, PostgreSQL, and other database
  drivers are build-time features.
- `clojure.spec.alpha` is not part of the default build. Do not plan on it
  without a `:deps` entry or a binary that reports the feature.
- The book's lists and this table name what is available in a standard build;
  the running `bb describe` wins when they disagree.

## Overriding a built-in version

Declare the newer artifact in `bb.edn`, then reload the namespace:

```clojure
{:deps {org.babashka/cli {:mvn/version "<version>"}}}
```

```clojure
(require '[babashka.cli :as cli] :reload)
```

- `bb print-deps --format deps` shows the version in the binary before and
  after.
- Only a pure Clojure library can be declared; Java libraries cannot enter the
  GraalVM classpath. Use a pod for native code.
- An override can break the integration the binary ships (task CLI handling,
  for example); run the project's tests after changing it.

## Choosing between lookalikes

| Need                 | Use                    | Not                                  |
| -------------------- | ---------------------- | ------------------------------------ |
| file paths and globs | `babashka.fs`          | shell `ls`/`find`                    |
| arguments            | `babashka.cli`         | manual `*command-line-args*` parsing |
| subprocesses         | `babashka.process`     | `clojure.java.shell`                 |
| HTTP                 | `babashka.http-client` | `curl` via `babashka.curl`           |
| JSON                 | `cheshire.core`        | `clojure.core/read-string`           |
| YAML                 | `clj-yaml.core`        | a hand-written parser                |
| unit tests           | `clojure.test`         | a bespoke assertion runner           |

The built-in choice is the one the binary can run with zero download. Reach for
the alternative only when its API fits the job better; say why in the change.
