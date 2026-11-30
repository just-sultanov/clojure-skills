# Runtime and execution

Running Babashka: entry points, scripts, stdin, exit codes, the REPL, packaging,
and the SCI limits that separate it from JVM Clojure. Built-in namespaces are
in [builtins.md](builtins.md); project config is in [bb-edn.md](bb-edn.md).

## Ground rules

- **Check the binary first.** `bb version` prints the runtime version and
  `bb describe` prints an EDN map with the SCI version, git sha, and feature
  flags. A namespace that is absent there does not exist.
- **A file is not a shell script.** `bb` evaluates Clojure; it does not run a
  shell. Invoke programs through [process.md](process.md), and use
  `bash -c` only when shell syntax is genuinely required.
- **`bb.edn` follows the entry point.** A file runs with the `bb.edn` next to
  it (since 1.3.177), otherwise the one in the current directory; `--config`
  names another. Relative paths in the config resolve against `bb.edn`.
- **Arguments are strings until a parser coerces them.** `-m` passes strings;
  `-x` and `babashka.cli` build a map and coerce its values. Do not mix the
  two conventions in one entry point.
- **Let the exit code speak.** An uncaught exception exits non-zero. Return
  `0`/non-zero deliberately from a test runner, a CI task, or a launcher.
- **Package only when the checkout is gone.** `uberscript` and `uberjar` make a
  self-contained artifact; they are not a fix for a missing `bb.edn`.

## Entry points

| Command                   | Runs                                                    |
| ------------------------- | ------------------------------------------------------- |
| `bb -e EXPR`              | one expression; `bb '(+ 1 2)'` is the same              |
| `bb FILE` / `bb -f FILE`  | a file, with `*command-line-args*`                      |
| `bb -m NS`                | `NS/-main` with string arguments                        |
| `bb -m NS/FN`             | any fully qualified function, with string arguments     |
| `bb -x NS/FN`             | a function called with one map parsed by `babashka.cli` |
| `bb tasks`                | list tasks from `bb.edn`                                |
| `bb run TASK` / `bb TASK` | run a task                                              |
| `bb repl`                 | interactive REPL                                        |
| `bb clojure ARGS`         | invoke the Clojure CLI, not Babashka                    |

- A first argument that starts with `(` is an expression, and an existing file
  name is a file; `-e` and `-f` make the intent explicit.
- `--` ends Babashka options: everything after it is `*command-line-args*`.
- Name resolution is file, then task, then built-in subcommand. Disambiguate
  with `bb ./foo`, `bb run foo`, or `bb --foo`.
- `-m` calls `NS/-main`; `-m NS/FN` calls any qualified function. `-x` is the
  `babashka.cli` route and is covered in [cli.md](cli.md).

```bash
bb -e '(+ 1 2 3)'
bb script.clj one two
bb -m my.app one two
bb -x my.app/run --port 8080
bb run test
```

## Script shape

```clojure
#!/usr/bin/env bb
(ns my.tool
  (:require [babashka.cli :as cli]))

(defn -main [& args]
  (let [{:keys [name]} (cli/parse-opts args
                        {:spec {:name {:default "world"}}})]
    (println "hello," name)))

(when (= *file* (System/getProperty "babashka.file"))
  (apply -main *command-line-args*))
```

- Make the file executable (`chmod +x`); the shebang resolves `bb` from `PATH`.
- `*file*` is the absolute path of the file being evaluated.
  `(System/getProperty "babashka.file")` is the file named on the command line,
  so the guard keeps `load-file` and a REPL load side-effect free.
- `*command-line-args*` is a seq of strings. `*input*` exists only in the
  `user` namespace for one-liners; a script reads `*in*`.
- A script's namespace maps to a path: `my.tool` is `my/tool.clj` under a
  `:paths` root, with hyphens in a namespace becoming underscores in the file
  name.

## Stdin and one-liners

| Flag       | `*input*` holds          | Output flag            |
| ---------- | ------------------------ | ---------------------- |
| none       | one EDN value            | `-O` writes EDN        |
| `-i`       | lazy seq of text lines   | `-o` writes text lines |
| `-I`       | lazy seq of EDN values   | `-O` writes EDN values |
| `--stream` | one value per evaluation | whichever flag fits    |

```bash
printf 'a\nb\n' | bb -i -o '(map str/upper-case *input*)'
printf '{:a 1} {:a 2}' | bb -I -O '(map :a *input*)'
```

In a script, write the equivalent explicitly:

```clojure
(ns my.stdin
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]))

(slurp *in*)                              ; whole text
(line-seq (io/reader *in*))               ; lazy lines
(edn/read *in*)                           ; one EDN value
```

## Exit codes

- An uncaught exception prints a triaged report and exits non-zero; add
  `--debug` for the internal stack trace.
- `(System/exit n)` sets the code. Use it at the end of a test runner or a
  launcher, after flushing output.
- `--force-exit` ends the process even when a non-daemon thread is alive;
  without it, a live thread keeps the process running.
- For a child process, `babashka.process/shell` throws on a non-zero exit,
  while `process` records `:exit` and waits for `check`/`deref`. In a task,
  `shell` throws unless `:continue true`.

## REPL

| Command                    | Starts                                             |
| -------------------------- | -------------------------------------------------- |
| `bb repl`                  | interactive REPL with JLine history and completion |
| `bb socket-repl [ADDR]`    | socket REPL, default `localhost:1666`              |
| `bb nrepl-server [ADDR]`   | nREPL server, default `127.0.0.1:1667`             |
| `bb repl --connect [ADDR]` | terminal client for an nREPL server                |

- `bb nrepl-server` writes `.nrepl-port` and removes it on exit.
- The REPL history file is `~/.bb_repl_history` by default;
  `BABASHKA_REPL_HISTORY` points it elsewhere.
- `bb repl` is a Babashka session. The JVM `clojure.main` workflow, aliases,
  and reload discipline are in `clojure-repl`; do not copy its startup flags
  into `bb`.

## Packaging

```bash
bb uberscript app.clj -m my.app
bb uberjar app.jar -m my.app
bb --jar app.jar
```

- `uberscript` collects `BABASHKA_PRELOADS`, the entry point, and every
  required namespace into one file; `uberjar` writes the same as a jar.
- `bb prepare` downloads the deps and pods named in `bb.edn` ahead of time;
  it is an optimization, not a required step.
- `bb print-deps --format deps` prints the built-in deps plus `bb.edn` deps;
  `--format classpath` prints the computed classpath.
- Package a stable entry point. A script that needs a checkout, a writable
  working tree, or an undeclared namespace is not packaged yet.

## Environment

| Variable                 | Effect                                                 |
| ------------------------ | ------------------------------------------------------ |
| `BABASHKA_CLASSPATH`     | classpath when `--classpath` is absent                 |
| `BABASHKA_PRELOADS`      | expressions or `load-file` runs before the entry point |
| `BABASHKA_DEPS_RESOLVER` | `jvm` selects the JVM dependency resolver              |
| `BABASHKA_REPL_HISTORY`  | REPL history file or directory                         |

- `--config FILE` replaces `bb.edn`; `--deps-root DIR` is the root for relative
  paths in it.
- `-Sdeps EDN` is merged as the last deps source; `-Sforce` recomputes the
  classpath; `--classpath CP` overrides the config entirely.

## SCI limits

Babashka runs on sci, an interpreter, and is compiled to a native binary with
GraalVM. The data types and most core functions match Clojure, but the runtime
is not the JVM:

- Only a pre-selected set of Java classes exists. You cannot add a Java class
  or a Java library at runtime.
- Loops and tight numeric code are slower than compiled JVM Clojure.
- `deftype` is limited to protocols, `Object`, and `IPersistentMap`;
  `definterface` is unsupported; `defprotocol` and `defrecord` are implemented
  with multimethods and maps; `reify` handles one class at a time.
- `pmap` and `future` work. Do not assume other JVM concurrency primitives
  beyond the namespaces the binary actually ships.
- `clojure-version` reports the SCI version, such as `1.12.7-SCI`; it is not
  the JVM project's Clojure version. Use `:min-bb-version`, not a guessed
  language version, to gate a script.
