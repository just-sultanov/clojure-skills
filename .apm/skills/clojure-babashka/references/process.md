# Child processes

Starting and controlling external programs with `babashka.process`: capture or
inherit streams, pass an environment, build pipelines, and report exit codes.
Task-level `shell` is in [tasks.md](tasks.md); files and paths are in
[fs.md](fs.md).

## Ground rules

- **Pass argv, not a shell string.** `process` and `shell` exec a program
  directly. Globs, pipes, and redirection need `bash -c` or Clojure code such
  as `babashka.fs/glob`; a shell string reintroduces quoting bugs.
- **Choose the helper by the stream contract.** `p/sh` captures both streams,
  `p/shell` inherits them and throws on failure, `p/process` is the async
  primitive.
- **Wait before reading `:exit`.** A process record's `:exit` is populated by
  `deref` or `check`; before that it is `nil`.
- **A pipeline has several exit codes.** A pipeline is successful only when
  every process in it succeeded; `check` each one.
- **Kill the tree, not just the parent.** A wrapper process can leave children
  behind; `destroy-tree` is the cleanup for a timeout or a cancelled task.

## Choose the function

| Function    | Streams                                            | Exit code                                       |
| ----------- | -------------------------------------------------- | ----------------------------------------------- |
| `p/process` | configurable; async                                | `:exit` after `deref`                           |
| `p/shell`   | inherits stdin/stdout/stderr by default            | throws on non-zero; `:continue true` suppresses |
| `p/sh`      | captures `:out` and `:err` as strings              | does not throw; inspect `:exit`                 |
| `p/$`       | macro around `process`, supports `~` interpolation | like `process`                                  |

```clojure
(require '[babashka.process :as p])

(p/sh "git" "rev-parse" "HEAD")             ; {:out "…\n" :err "" :exit 0}
(p/shell "git" "status")                    ; prints, throws on failure
(-> (p/process {:out :string} "git" "status") deref :out)
```

## Options

| Option                         | Effect                                |
| ------------------------------ | ------------------------------------- |
| `:in`, `:out`, `:err`          | stream or file to copy from/to        |
| `:out :string`, `:err :string` | capture into a string                 |
| `:out :bytes`                  | capture into a byte array             |
| `:inherit`                     | inherit all three streams             |
| `:out :discard`                | discard a stream                      |
| `:prev`                        | pipe a previous process's output here |
| `:dir`                         | working directory                     |
| `:env`, `:extra-env`           | replace or add environment variables  |
| `:shutdown`                    | hook run when the child ends          |
| `:exit-fn`                     | function called on exit (JDK 11+)     |

- `:out` and `:err` also accept a `java.io.File`, or `:write`/`:append` with
  `:out-file`/`:err-file`.
- Captured streams are available only after the process is dereferenced or
  checked.
- `:extra-env` adds to the inherited environment; `:env` replaces it. Prefer
  `:extra-env` unless a clean environment is the point.

## Waiting and failure

```clojure
(let [proc (p/process {:out :string} "make" "test")]
  (p/check proc)                            ; throws on non-zero
  (println (:out @proc)))
```

- `(deref proc)` waits and returns the record with `:exit` set.
- `p/check` waits and throws on a non-zero exit.
- `p/alive?`, `p/pid`, `p/destroy`, and `p/destroy-tree` inspect and stop a
  running process; `destroy-tree` also stops descendants.
- A timeout is a `deref` timeout plus an explicit kill:

  ```clojure
  (let [proc (p/process "sleep" "30")]
    (when (= ::timeout (deref proc 1000 ::timeout))
      (p/destroy-tree proc)))
  ```

## Pipelines

```clojure
(-> (p/process "printf" "a\nb\n")
    (p/process "grep" "b")
    p/pipeline
    last
    :out
    slurp)                                   ; "b\n"
```

- `->` threads the process record; `p/pipeline` returns every process in the
  pipeline and `last` gives the rightmost one.
- For a long-running or buffered pipeline, build it with `p/pipeline` and
  `p/pb` instead of `->`, so the processes start as one pipeline:

  ```clojure
  (p/pipeline (p/pb "tail" "-f" "log.txt")
              (p/pb "cat")
              (p/pb {:out :inherit} "grep" "5"))
  ```

- Check all stages: `(run! p/check (p/pipeline ...))`.

## Environment and directory

```clojure
(p/shell {:dir "subproject"
          :extra-env {"MODE" "test"}}
         "make" "check")
```

- `:dir` is the child's working directory; it does not change the parent.
- `:extra-env` keys and values are strings.
- `p/exec` replaces the current process image when a launcher should hand its
  pid and signal handling to the child; it does not return on success.

## The `$` macro

`p/$` is a terse `process` with unquote interpolation:

```clojure
(let [dir "src"]
  (-> (p/$ {:out :string} ls ~dir) deref :out))
```

- The first map is options; the remaining forms are the command and argv.
- `~` interpolates a Clojure value into the argv; the value is stringified and
  passed as one argument, not re-parsed by a shell.
- For anything longer than a one-off, the explicit `process` call is easier to
  read and test.

## Security

- Never splice user input into a command string. Pass each value as its own
  argument; `tokenize` only splits a trusted, fixed command.
- A path from `fs/which` or `fs/exec-paths` is a `Path`; `str` it before
  passing it as an argument.
- A child inherits the parent's environment unless `:env` replaces it; do not
  leak secrets through `:extra-env` into logs.
- A wrapper that starts a server or a watcher needs a shutdown hook; otherwise
  a failed task leaves the child running.
