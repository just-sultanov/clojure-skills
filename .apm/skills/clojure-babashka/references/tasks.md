# Tasks

The `:tasks` map in `bb.edn`: task forms, hooks, dependencies, CLI integration,
and the `shell`/`clojure` helpers. The config file is in [bb-edn.md](bb-edn.md);
child-process details are in [process.md](process.md).

## Ground rules

- **A task is a named expression, not a shell script.** Write Clojure and call
  `shell` for a program; do not turn the task body into a bash string.
- **Dependencies belong in `:depends`.** A task that runs another with `run`
  hides the ordering from `bb tasks` and from `--parallel`.
- **Arguments come from `*command-line-args*` or `:exec-fn`.** Use the CLI
  integration for options; do not parse `System/getenv` or split a string.
- **A failing child must fail the task.** `shell` throws by default; use
  `:continue true` only when the caller handles `:exit`.
- **Hidden helpers start with `-`.** A task named `-target` is callable but not
  listed by `bb tasks`.

## Shape

```clojure
{:paths ["src" "test" "bb"]
 :tasks
 {:init (defn now [] (java.time.Instant/now))
  :requires ([babashka.fs :as fs])
  :enter (println "==>" (:name (current-task)))
  clean {:doc "Remove the build output"
         :task (fs/delete-tree "target")}
  test {:doc "Run the test suite"
        :task ((requiring-resolve 'test-runner/-main))}
  greet {:exec-fn my.tasks/greet :exec-args {:name "world"}}
  all {:depends [clean test greet]}}}
```

- A task value is an expression or a map with `:task`; use the map form as soon
  as the task needs `:doc`, `:depends`, or CLI options.
- `:init` runs before any task and is the place for helper defs and constants.
- `:requires` at the `:tasks` level loads namespaces for every task; a task's
  own `:requires` applies only to that task.
- `:enter` and `:leave` run before and after each task; a task can override
  either with its own value or `nil`.

## Task options

| Key                 | Effect                                                  |
| ------------------- | ------------------------------------------------------- |
| `:task`             | the expression to evaluate                              |
| `:doc`              | description for `bb tasks`; a vector for multiple lines |
| `:requires`         | namespace requires for this task                        |
| `:extra-paths`      | paths added for this task                               |
| `:extra-deps`       | deps added for this task                                |
| `:enter`, `:leave`  | task-local hooks                                        |
| `:depends`          | tasks that run first, in order                          |
| `:exec-fn`          | fully qualified function called with parsed options     |
| `:cmd`              | subcommand map, or a vector of pairs to keep order      |
| `:cli`              | `babashka.cli` options for the task                     |
| `:exec-args`        | default arguments for `:exec-fn`/`:cmd`                 |
| `:override-builtin` | allow a task name that shadows a built-in command       |

## Running

```bash
bb tasks                 # list tasks with docs
bb run test              # run one task
bb test                  # the same, unless a file has that name
bb run --prn sum         # print the task's return value
bb run --parallel dev    # run dependencies in parallel
```

- Task expressions do not print their return value; `--prn` does.
- `:depends` is the normal ordering mechanism. `(run 'other)` is an explicit
  call inside the expression; `(run 'other {:parallel true})` runs the
  dependencies of `other` in parallel.
- `bb tasks` prints tasks in the order they appear; hidden names are omitted.

## CLI integration

Use `:exec-fn` with a function whose metadata declares the options:

```clojure
(ns my.tasks
  (:require [babashka.process :as p]))

(defn greet
  "Greet someone"
  {:org.babashka/cli {:spec {:name {:desc "Who to greet"
                                    :default "world"}}
                      :alias {:n :name}}}
  [{:keys [name]}]
  (p/shell "printf" (str "hello, " name "\n")))
```

```clojure
{:tasks {greet {:exec-fn my.tasks/greet
                :exec-args {:name "world"}}}}
```

```bash
bb greet --name bb
bb greet --help
```

- `:exec-args` values are defaults and are not coerced; pass them in their
  final form.
- `:cmd` adds subcommands. A map is fine when order does not matter; a vector
  of `["name" {...}]` pairs preserves the displayed order.
- `:cli` carries `babashka.cli` options such as `:epilog`; set it to a var when
  an option is a function.
- `:depends` makes the dependency's options visible in `--help` under
  "Inherited options"; `:restrict true` in the function metadata limits the map
  to the options that function declares.
- In a task body, `(exec 'my.tasks/fn)` calls the same CLI machinery with
  `:exec-args` from the task. See [cli.md](cli.md).

## `shell` and `clojure`

Both helpers return a `babashka.process` record and throw on a non-zero exit
unless `:continue true`:

```clojure
(shell "npm install" "-g" "nbb")             ; first string is tokenized
(shell {:out :string} "git" "rev-parse" "HEAD")
(shell {:dir "subproject" :extra-env {"FOO" "bar"}} "ls")
(clojure "-M:test")                          ; the JVM Clojure CLI
```

- Only the first string is tokenized; the remaining arguments are literal.
  `(shell "npm install" "-g nbb")` is wrong; use two arguments.
- `shell` does not invoke a shell. `(shell "rm -rf target/*")` does not expand
  the glob; call `bash -c` only when that shell behavior is required.
- `:out :string` captures output; `:out "file"` writes it; `:dir` sets the
  working directory; `:extra-env` adds environment variables.
- `clojure` runs the Clojure CLI through deps.clj; its arguments are the same
  as `clj`/`clojure`. Use it for a JVM test or build step, not to load a
  Babashka namespace.
- A task that must inspect a failed child uses `:continue true` and checks
  `:exit`; otherwise let the throw fail the task.

## Names

- Task names must be valid var names; `foo/bar` is not a task name. Use
  `foo-bar`, `foo:bar`, or `foo_bar` for grouping.
- A leading `-` makes the task private to `bb tasks`.
- A file name wins over a task, which wins over a built-in subcommand. Use
  `bb ./foo`, `bb run foo`, or `bb --foo` to choose.
- A task that shadows a built-in needs `:override-builtin true`; without it,
  Babashka warns.
- A task named like a `clojure.core` var works, but qualify the core var
  (`clojure.core/format`) inside `:enter`, `:leave`, and dependencies.
