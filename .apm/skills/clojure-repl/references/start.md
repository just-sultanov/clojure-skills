# Starting and attaching

Launching a `clojure.main` REPL with the Clojure CLI or Java, applying an
alias, starting a socket REPL, and shutting a session down. Reloading is in
[reload.md](reload.md); dependency declarations are in `clojure-deps`.

## Ground rules

- **Start from the project root.** The CLI reads `./deps.edn`; a REPL started
  elsewhere sees only the user deps and whatever paths the alias adds.
- **`clj` is `clojure` plus `rlwrap`.** Use `clj` at a terminal for history
  and editing, `clojure` in scripts and CI where no terminal exists.
- **An alias changes the classpath, not the mode.** `-A:alias` and
  `-M:alias` apply aliases to a REPL; an alias with `:main-opts` runs a
  main instead, and `-X`/`-T` never start a REPL.
- **The classpath is computed once.** A lib added to `deps.edn` after startup
  is invisible until the JVM restarts.
- **A socket REPL is an unauthenticated shell over TCP.** It has no
  authentication, no TLS, and the full authority of the process; the default
  loopback binding is the only safety. For a remote host, tunnel it and
  restrict access, and never expose the port.
- **One `user.clj` per classpath.** The runtime loads `user.clj` from the
  classpath at startup, before `-main`. Keep it in a development-only path
  such as `dev/`, not in `src/` that ships in a jar, because every startup
  pays its load time.
- **`user` is not a project namespace.** `*ns*` starts as `user`; require and
  enter the namespace under change before evaluating project code.
- **Report before the main option.** `--report` is a `clojure.main` init
  option: `clj -M --report stderr -m app`, not `-m app --report stderr`.
- **The property is read once.** Changing `clojure.server.*` requires a
  restart; use `start-server` for a server opened at runtime.
- **A REPL alias is project config.** Record it in `deps.edn` with the paths
  and deps the session needs, and name it in the project docs; do not rely on
  a user-level alias.

## The CLI

```bash
clj                             # REPL in the user namespace
clj -M                          # the same, explicit clojure.main
clj -M:dev                      # alias with extra paths, deps, or JVM opts
clj -A:dev                      # alias applied to the REPL
clj -M -r                       # -r is clojure.main's --repl
clj -M -e '(+ 1 2)'             # evaluate, print 3, no REPL
clj -M --report stderr -m app   # run -main, report errors on stderr
```

- With no exec opt, or with `-A` or `-M` and no `:main-opts`, the CLI starts
  `clojure.main` with no arguments, which is a REPL.
- `clj -M:dev` reads `:main-opts` from `:dev`. If it contains `["-m" "app"]`,
  the app runs; keep the dev alias free of `:main-opts` when it is the REPL
  alias.
- `-A` is the only exec opt the REPL takes. `clj -A:alias` starts the REPL
  with the alias applied unless the alias carries `:main-opts`, which run
  instead as a deprecated main; the CLI warns and suggests `-M`. A legacy
  `clj -A:test` therefore runs the test suite, not a REPL.
- Every `-J…`, `-S…`, and `-P` option goes before the exec opt. Arguments
  after `-M` are passed to `clojure.main`.
- `clj -M script.clj` runs a script; without `-M` the same form is
  deprecated.

## `clojure.main` without the CLI

The CLI only computes a classpath and launches Java. The same REPL is
available from any classpath:

```bash
java -cp "$(clojure -Spath)" clojure.main
java -cp "$(clojure -Spath)" clojure.main -e '(println *clojure-version*)'
```

`clojure.main` options:

| Option                | Effect                                            |
| --------------------- | ------------------------------------------------- |
| `-i`, `--init path`   | load a file or classpath resource before the REPL |
| `-e`, `--eval string` | evaluate; print non-nil values                    |
| `-r`, `--repl`        | run a REPL                                        |
| `-m`, `--main ns`     | run `ns/-main` with `*command-line-args*`         |
| `--report target`     | `file` (default), `stderr`, or `none`             |
| `-`                   | run a script from standard input                  |
| `-h`, `-?`, `--help`  | print usage and exit                              |

Init options may repeat but must come before a main option. The `ns` used
with `-m` is resolved on the classpath, and `*command-line-args*` holds the
arguments after the main option.

## A socket REPL

A socket server is configured by a JVM system property read at startup:

```bash
clj -J-Dclojure.server.repl='{:port 5555 :accept clojure.core.server/repl}'
```

This starts the local REPL and a server on port 5555. In a program or a
container, put the same `-D` in the JVM options instead. Connect with any TCP
client:

```text
$ nc 127.0.0.1 5555
user=> (+ 1 2)
3
user=> :repl/quit
```

- One server starts per property named `clojure.server.<name>`.
- `:port` and `:accept` are required; the property name supplies `:name`.
- `:address` defaults to loopback; `:bind-err` defaults to true and binds
  `*err*` to the client; `:server-daemon` and `:client-daemon` default to
  true.
- `:accept` is a namespaced symbol; `clojure.core.server/repl` is the
  interactive REPL, and `clojure.core.server/prepl` is the structured one for
  programs.
- `:repl/quit` closes only that client session; it does not stop the server.

A program can start and stop a server at runtime:

```clojure
(clojure.core.server/start-server
  {:name "repl" :port 5555 :accept 'clojure.core.server/repl})
(clojure.core.server/stop-server "repl")   ; or (stop-server) in that session
(clojure.core.server/stop-servers)
```

`start-server` requires `:name`, unlike the property form. The server threads
are daemons by default, so they do not keep the JVM alive; a client thread
can be stopped from its own session with `(stop-server)`.

## Leaving

- Ctrl-D (end of input) ends a `clojure.main` REPL; `clojure.main` then calls
  `System/exit 0`, so shutdown hooks run and agent threads do not hang the
  process.
- `:repl/quit` closes a socket client. Closing the connection has the same
  effect.
- `(System/exit 0)` ends the whole JVM and is the last resort for a stuck
  process; use it only when a normal exit is impossible.
- Before leaving, remove temporary vars and stop servers you started. A
  process left running keeps its port, threads, and state.
