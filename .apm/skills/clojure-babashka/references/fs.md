# Files and paths

File-system work with `babashka.fs`: paths, predicates, reads and writes,
globs, tree walks, copies, deletes, temp files, and executable lookup. Child
processes are in [process.md](process.md); YAML and JSON files are in
[data.md](data.md).

## Ground rules

- **Use `babashka.fs`, not `java.io.File`.** It wraps `java.nio.file`, coerces
  strings, `File`s, and `Path`s, and works the same on Linux, macOS, and
  Windows.
- **A shell glob is not a Clojure glob.** `fs/glob` matches paths; the shell is
  not involved. Do not build a command string to list files.
- **Delete the narrowest thing that is safe.** `fs/delete` removes one path;
  `fs/delete-tree` removes a directory tree and is not undoable.
- **Resolve a relative path deliberately.** `fs/path` is relative to the
  process working directory; `fs/absolutize` and `fs/canonicalize` make the
  base explicit.
- **A `Path` is not a string.** `str` it for display or for an external
  process; keep the `Path` for further `fs` calls.

## Common operations

| Task                         | Function                                                            |
| ---------------------------- | ------------------------------------------------------------------- |
| build a path                 | `fs/path`, `fs/file`                                                |
| current and home directories | `fs/cwd`, `fs/home`                                                 |
| absolutize or normalize      | `fs/absolutize`, `fs/canonicalize`, `fs/normalize`                  |
| name, parent, extension      | `fs/file-name`, `fs/parent`, `fs/extension`, `fs/split-ext`         |
| test a path                  | `fs/exists?`, `fs/regular-file?`, `fs/directory?`, `fs/executable?` |
| read and write text          | `fs/slurp`, `fs/spit`                                               |
| read and write lines         | `fs/read-all-lines`, `fs/write-lines`                               |
| read and write bytes         | `fs/read-all-bytes`, `fs/write-bytes`                               |
| size and time                | `fs/size`, `fs/last-modified-time`, `fs/modified-since`             |
| create directories           | `fs/create-dir`, `fs/create-dirs`                                   |
| list one directory           | `fs/list-dir`, `fs/list-dirs`                                       |
| match a pattern              | `fs/glob`, `fs/match`                                               |
| walk a tree                  | `fs/walk-file-tree`                                                 |
| copy, move, delete           | `fs/copy`, `fs/copy-tree`, `fs/move`, `fs/delete`, `fs/delete-tree` |
| temp files                   | `fs/create-temp-file`, `fs/create-temp-dir`, `fs/with-temp-dir`     |
| find an executable           | `fs/which`, `fs/which-all`, `fs/exec-paths`                         |
| XDG directories              | `fs/xdg-config-home`, `fs/xdg-cache-home`, `fs/xdg-data-home`       |
| archive                      | `fs/zip`, `fs/unzip`, `fs/gzip`, `fs/gunzip`                        |

## Paths

```clojure
(require '[babashka.fs :as fs])

(def root (fs/absolutize "target"))
(def file (fs/path root "logs" "app.log"))

(str file)                 ; "…/target/logs/app.log"
(fs/directory? root)       ; true or false
(fs/parent file)           ; …/target/logs
(fs/extension file)        ; "log"
```

- `fs/path` joins components with the platform separator; `fs/file` returns a
  `java.io.File` when an API needs one.
- `fs/expand-home` expands `~`; `fs/absolutize` uses the current directory;
  `fs/canonicalize` also resolves symlinks and fails on a missing path.
- `fs/relativize`, `fs/starts-with?`, and `fs/ends-with?` compare paths without
  string concatenation.

## Reading and writing

```clojure
(fs/write-lines (fs/path "target" "names.txt") ["ada" "grace"])
(fs/read-all-lines (fs/path "target" "names.txt"))   ; ["ada" "grace"]

(fs/create-dirs (fs/path "target" "logs"))
(fs/spit (fs/path "target" "logs" "app.log") "started\n" {:append true})
```

- `fs/slurp` and `fs/spit` take `:charset` and, for `spit`, `:append true`;
  they do not expose every `clojure.core` option.
- `fs/write-lines` adds the platform line separator; use `fs/write-bytes` when
  the bytes must be exact.
- `fs/update-file` reads, transforms, and writes text; use it instead of a
  manual read-modify-write when UTF-8 text is the whole content.

## Globs and walks

```clojure
(fs/glob "." "**.clj")                    ; recursive because of **
(fs/glob "src" "*.cljc" {:recursive false})
(fs/glob "." "**{.clj,cljc}" {:hidden true})
```

- A pattern containing `**` or `/` recurses unless `:recursive false`.
- Hidden files are excluded by default; `:hidden true` includes them. A pattern
  starting with a dot implies `:hidden`.
- `fs/walk-file-tree` takes visitor functions such as `:visit-file`; each
  receives the path and its attributes and returns `:continue`,
  `:skip-subtree`, `:skip-siblings`, or `:terminate`. Use it when the decision
  depends on more than a filename:

  ```clojure
  (fs/walk-file-tree "src"
    {:visit-file (fn [file _attrs]
                   (when (= "clj" (fs/extension file))
                     (println (str file)))
                   :continue)})
  ```

## Temp files and cleanup

```clojure
(fs/with-temp-dir [dir {:prefix "job"}]
  (let [input (fs/path dir "input.txt")]
    (fs/spit input "payload")
    (process-file input)))
```

- `fs/with-temp-dir` deletes the directory on exit, including on an exception;
  prefer it to a manual `create-temp-dir` + `try/finally`.
- `fs/delete-on-exit` registers a single path; it is not a substitute for
  cleaning a directory tree.
- A temp directory is not a lock. Two processes with the same fixed name still
  race; let `fs/create-temp-dir` choose the name.

## Executables and rebuilds

```clojure
(fs/which "clj-kondo")                    ; Path or nil
(fs/exec-paths)                           ; every PATH entry

(when (seq (fs/modified-since "target/app.jar"
                              (fs/glob "src" "**.clj")))
  (build!))
```

- `fs/which` searches `PATH` and returns the first executable; it is the
  cross-platform alternative to `which` in a shell.
- `fs/modified-since` compares a target with a set of sources; it is the
  standard guard in a `bb.edn` build task.
- `fs/exec-paths` returns `Path`s, not strings; `str` them before passing to a
  process that expects text.
