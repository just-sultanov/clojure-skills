# Runtime and execution

Running Babashka: entry points, scripts, stdin, exit codes, and environment.
REPL sessions are in [repl.md](repl.md), packaging in
[packaging.md](packaging.md), and the SCI differences in [sci.md](sci.md).
Built-in namespaces are in [builtins.md](builtins.md); project config is in
[bb-edn.md](bb-edn.md).

## Ground rules

- **Check the binary before the feature.** `bb version` and `bb describe` name
  the runtime and its feature flags; [builtins.md](builtins.md) owns the
  feature inventory and [bb-edn.md](bb-edn.md) the version gate.
- **A file is not a shell script.** `bb` evaluates Clojure; it does not run a
  shell. Invoke programs through [process.md](process.md), and use
  `bash -c` only when shell syntax is genuinely required.
- **Arguments are strings until a parser coerces them.** `-m` passes strings;
  `-x` and `babashka.cli` build a map and coerce its values. Do not mix the
  two conventions in one entry point.
- **Let the exit code speak.** An uncaught exception exits non-zero. Return
  `0`/non-zero deliberately from a test runner, a CI task, or a launcher.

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

## Environment

- `BABASHKA_PRELOADS` runs expressions or `load-file` before the entry point.
- `BABASHKA_CLASSPATH` and `BABASHKA_DEPS_RESOLVER` feed classpath and
  dependency resolution; [bb-edn.md](bb-edn.md) owns their precedence.
- `BABASHKA_REPL_HISTORY` is in [repl.md](repl.md).

The config and classpath flags (`--config`, `--deps-root`, `--classpath`,
`-Sdeps`, `-Sforce`) and their merge order are in [bb-edn.md](bb-edn.md).
