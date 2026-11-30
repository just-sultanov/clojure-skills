# Clojure CLI reference

Invoking `clj`/`clojure`: sources and merge order, exec modes, options,
quoting, classpath construction, and directories. The file format is in
[deps-edn.md](deps-edn.md); tool invocation is in [tools.md](tools.md).

## Ground rules

- **One exec mode per run.** Choose `-M`, `-X`, or `-T` by what runs; with no
  exec opt the CLI starts a REPL, which is `clojure-repl` territory. `-A`
  is not a mode: it adds aliases to whichever mode runs.
- **CLI options come first.** Every `-S…`, `-J…`, and `-P` option goes before
  the exec opt. Everything after it is passed to the program.
- **Prefer `clojure` in scripts.** `clj` adds `rlwrap` for interactive editing;
  `clojure` is the non-interactive command.
- **Do not run with implicit main.** `clj script.clj` without `-M` is
  deprecated; write `clj -M script.clj`.

## Sources and merge order

The CLI merges up to four `deps.edn` sources:

1. Root deps, embedded in `tools.deps`: `org.clojure/clojure`, `:paths
["src"]`, the `:deps` and `:test` aliases, Maven Central, and Clojars.
2. User deps from the config directory, usually empty.
3. Project deps from `./deps.edn`.
4. Extra deps from `-Sdeps`, applied last.

The merge is `merge-with merge`, except `:paths`: only the last source's
`:paths` survives. Two exceptions:

- `-T` removes the project `:deps` and replaces the project paths with `.`.
- `-Srepro` drops the user deps from the merge.

## Exec modes

| Mode          | Runs                                       | Reads                             |
| ------------- | ------------------------------------------ | --------------------------------- |
| none          | REPL (`clojure.main`)                      | `:jvm-opts`, classpath keys       |
| `-M[aliases]` | `clojure.main`: `-m`, `-e`, a script, args | `:main-opts`, classpath, JVM      |
| `-X[aliases]` | one function, called with one map          | `:exec-fn`, `:exec-args`, `:ns-*` |
| `-T[name]`    | one tool function outside the project      | tool `:deps`, `:ns-default`       |

```bash
clj -M:test                     # -m from :main-opts in :test
clj -M -m my.app arg            # main namespace, args after -M
clj -M -e '(+ 1 1)'             # one expression
clj -M script.clj               # a script
clj -X:test                     # :exec-fn from :test
clj -X my.ns/fn :key 1          # function named on the command line
clj -T:build jar                # build function in :build
```

- `-A` combines aliases into the run in every mode and is the only exec opt
  the REPL takes. `clj -A:test` starts a REPL with the test paths unless
  the aliases carry `:main-opts`, which then run as a deprecated main; the
  CLI warns and points at `-M`.
- `-M` aliases supply `:main-opts`; args after `-M` append to them.
- `-X` passes one map: `:exec-args`, command-line key paths, then a trailing
  map. `:ns-default` resolves an unqualified `:exec-fn`, `:ns-aliases`
  resolves a qualifier.
- `-T` is the same call convention with a tool classpath. The function is
  mandatory on the command line. See [tools.md](tools.md).
- `-X` and `-T` accept `-` as the trailing argument to read the rest of the
  args from stdin (CLI 1.11.1.1347+).

## Options

| Option        | Effect                                       |
| ------------- | -------------------------------------------- |
| `-Sdeps EDN`  | extra deps source, last in the merge         |
| `-Srepro`     | ignore the user `deps.edn`                   |
| `-Spath`      | print the computed classpath                 |
| `-Stree`      | print the dependency tree and selections     |
| `-Scp CP`     | use this classpath instead of computing one  |
| `-Sforce`     | recompute and recache the classpath          |
| `-Sverbose`   | print config, cache, and path discovery      |
| `-Sdescribe`  | print the CLI's configuration as edn         |
| `-Strace`     | write a large expansion trace to `trace.edn` |
| `-Sthreads N` | set the dependency expansion thread count    |
| `-P`          | resolve and download deps, do not run        |
| `-Jopt`       | pass a JVM option (the `-J` is stripped)     |
| `--version`   | print the CLI version to stdout              |
| `--help`      | print usage                                  |

Common combinations:

```bash
clj -Srepro -Stree                    # resolution without user config
clj -Sdeps '{:deps {org.clojure/core.async {:mvn/version "1.6.681"}}}'
clj -P -M:test                        # download test deps, run nothing
clj -J-Xmx1g -M:test                  # 1 GB heap for the test run
clj -Spath | tr ':' '\n'              # one classpath entry per line
```

`tr ':'` is POSIX shell and POSIX classpath syntax; Windows separates
classpath entries with `;`.

`-Sdeps` needs edn quoting; single quotes for the shell, double quotes for
strings, e.g. `-Sdeps '{:deps {my/lib {:mvn/version "1.0.0"}}}'`. The examples
in this file assume a POSIX shell; PowerShell and cmd quote edn differently.

## Quoting arguments

Keys and values after `-X` or `-T` are read as edn. Numbers, booleans, `nil`,
symbols, and keywords need no quoting. Quote strings, vectors, maps, sets,
and lists:

```bash
clj -X:run :port 8080 :host '"0.0.0.0"'
clj -X:run '[:server :port]' 8080          # nested key path, assoc-in style
clj -X:run '{:port 8081 :host "0.0.0.0"}'  # trailing map
clj -X:run :aliases '[:test :dev]'
```

## Classpath construction

The classpath is, in order:

1. Alias `:extra-paths`, in the order of the last alias that supplies them.
2. Project `:paths`.
3. Dependency paths (jars or source directories), ordered by depth from the
   root deps, then alphabetically by lib name.
4. Any `:classpath-overrides` replacements.

Inspect it with `-Spath`; inspect the choices with `-Stree`. A duplicate
namespace or resource at two classpath roots is a bug, not an override.

JVM options are concatenated from the CLI's hard-coded options, `JAVA_OPTS`,
alias `:jvm-opts`, and `-J` flags, in that order. The JVM decides any
conflict; the CLI does not deduplicate.

## Directories

- **Project directory** is the current directory; its `deps.edn` is the
  project source. There is no remote-project option.
- **Config directory** is `$CLJ_CONFIG`, else `$XDG_CONFIG_HOME/clojure`, else
  `~/.clojure`. It holds the user `deps.edn` and installed tools.
- **Cache directory** is `./.cpcache` when a writable project `deps.edn` exists.
  Otherwise it is `$CLJ_CACHE`, else `$XDG_CACHE_HOME/clojure`, else the config
  directory's `.cpcache` (`~/.clojure/.cpcache` by default). Ignore it in git;
  delete it or use `-Sforce` when the classpath looks stale.

Environment variables that change resolution include `CLJ_CONFIG`,
`XDG_CONFIG_HOME`, `CLJ_CACHE`, `XDG_CACHE_HOME`, `CLJ_JVM_OPTS`,
`JAVA_CMD`, `JAVA_HOME`, `JAVA_OPTS`, `GITLIBS`, `GITLIBS_COMMAND`,
`GITLIBS_DEBUG`, and `CLOJURE_CLI_ALLOW_HTTP_REPO`.

## CI sequence

```bash
clj --version                 # log the pinned CLI version
clj -P -M:test                # resolve and download
clj -M:test                   # run tests
clj -T:build jar              # build the artifact
```

Keep the CLI version in the image or setup step; the project's `deps.edn` only
pins the Clojure language and libs, not the CLI. Cache `~/.m2/repository` and
`~/.gitlibs`, not `.cpcache`.
