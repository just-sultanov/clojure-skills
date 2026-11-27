# Tools and `-T`

Running tool functions with `-T`, installing tools by name, and calling a tool
from Clojure with `invoke-tool`. Exec-mode basics are in [cli.md](cli.md);
alias keys are in [deps-edn.md](deps-edn.md).

## Ground rules

- **A tool is a lib of functions, not a project.** Tool functions take one
  map and run with a classpath that has no project deps or paths. Anything the
  function needs from the project must be passed in.
- **A tool alias is project config; an installed tool is user config.** Use
  `-T:alias` when the project should pin and share the tool. Install by name
  only for tools you run across projects.
- **Pin the tool.** An installed tool keeps the coordinate it was installed
  with; reinstall it to change versions. A tool alias pins the coordinate in
  `deps.edn`.
- **Name the function.** `-T` requires `fn` on the command line; `:exec-fn` is
  an `-X` key and is ignored by `-T`.

## `-T` semantics

`clojure [clj-opts] -T[name|aliases] a/fn [kpath v]* kv-map?`

- The project `:deps` are removed and the project paths are replaced by `.`.
- The root deps still supply Clojure.
- The tool alias supplies the rest with `:deps` (synonym `:replace-deps`) and
  `:paths`.
- `:ns-default` resolves an unqualified function; `:ns-aliases` resolves a
  qualifier.

```clojure
{:aliases
 {:lint {:deps {clj-kondo/clj-kondo {:mvn/version "2026.11.26"}}
         :ns-default clj-kondo.main}}}
```

```bash
clj -T:build jar                    # function jar in namespace build
clj -T:lint run --lint src test     # tool alias, function, args
```

`-T` and `-X` share the argument syntax: alternating key paths and values,
then an optional trailing map. The same edn quoting rules apply.

## Installed tools

The CLI installs a tool manager under the name `tools`:

```bash
clj -Ttools install io.github.clojure/tools.deps.graph \
  '{:git/tag "v1.1.68" :git/sha "6971bb4"}' :as deps-graph
clj -Ttools install-latest :lib io.github.clojure/tools.deps.graph :as deps-graph
clj -Ttools install-latest :tool deps-graph
clj -Ttools list
clj -Ttools show :tool deps-graph
clj -Ttools remove :tool deps-graph
clj -Tdeps-graph graph :format :edn
```

The install coordinate is a normal deps coordinate; a git coordinate may name
only the lib and tag, with the sha resolved at install time. The `:as` name is
what `-T<name>` uses.

A tool can ship default configuration in its own `deps.edn`:

```clojure
{:tools/usage {:ns-default my.tool.api
               :ns-aliases {t my.tool.api}
               :exec-args {:format :text}}}
```

These values are merged into the tool's arg map at install time, so an
installed tool behaves the same on every project.

## Calling a tool from Clojure

`clojure.tools.deps.interop/invoke-tool` runs a tool in another process and
returns its value. It is in `clojure.tools.deps.interop` from Clojure 1.12 and
needs CLI 1.11.1.1347 or newer; the version gate is in `clojure-versions`.

```clojure
(require '[clojure.tools.deps.interop :as interop])

(interop/invoke-tool {:tool-alias :build
                      :fn 'build/jar
                      :args {:env :prod}})
;; => the function's return value
```

Arguments:

- `:tool-alias` or `:tool-name` — one is required.
- `:fn` — a symbol, required.
- `:args` — the map passed to the function.
- `:preserve-envelope` — return the raw envelope instead of the value.

Behavior:

- The tool runs with the same argument protocol as `-X`/`-T`.
- A returned value comes back as edn, so it must be printable and readable.
- A thrown exception becomes an `ex-info` in the caller, with the tool's
  `Throwable->map` data as `ex-data`.
- Stdout and stderr are not captured unless the envelope asks for it.

The envelope has `:tag` (`:ret` or `:err`), `:val`, `:out`, `:err`, and `:ms`.
The protocol keys `:clojure.exec/invoke`, `:clojure.exec/out`, and
`:clojure.exec/err` are removed from the args before the function runs:

```clojure
(interop/invoke-tool
  {:tool-alias :deps
   :fn 'list
   :args {:format :edn :clojure.exec/out :capture}
   :preserve-envelope true})
;; => {:tag :ret, :val "...", :out "...", :ms 42}
```

## Rules

- **The tool does not inherit the project.** Pass paths, namespaces, or config
  explicitly; `System/getProperty "clojure.basis"` is not the project basis
  for a tool run.
- **`-T:alias` for shared tools, `-Tname` for personal ones.** A tool the
  project depends on belongs in `deps.edn` where review and CI can see it.
- **Do not install tools in CI.** Use `-T:alias` with a pinned coordinate;
  installing mutates the user config and makes the run order-dependent.
- **Keep the tool's deps out of the project.** A tool alias's `:deps` replace
  the project deps; adding a tool through `:extra-deps` in a project alias
  leaks it onto the program classpath.
- **Prefer `invoke-tool` over shelling out.** It returns data and preserves
  exception data, so the caller can report the tool's failure without parsing
  stderr.
- **One process boundary.** `invoke-tool` starts the CLI again; do not call it
  in a hot loop, and do not expect in-process state such as dynamic vars to
  cross over.
