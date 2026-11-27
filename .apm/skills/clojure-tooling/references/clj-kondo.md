# clj-kondo

Finds structural and semantic errors: unresolved symbols, unused bindings,
invalid arities, redefined vars, and dialect mistakes. It is a static analyzer,
not a compiler, and its default linters already encode many style rules, so a
project normally adds only the linters it wants on.

## Commands

```bash
clj-kondo --lint src test          # lint whole paths
clj-kondo --lint src/foo/core.clj  # lint the files you changed
clj-kondo --lint -                 # lint STDIN
```

Findings print as `file:line:column: level: message` and exit non-zero.
`--fail-level error` fails only on errors; `--report-level error` hides the
lower levels, which keeps CI output readable.

## Project setup

clj-kondo keeps a cache and analysis next to the project config:

```bash
mkdir -p .clj-kondo
clj-kondo --lint "$(clojure -Spath)" --dependencies --parallel --copy-configs
clj-kondo --lint src test
```

The first command analyzes the resolved classpath, imports configs published by
libraries, and populates the cache; run it after a dependency change. The
second lints the project. Add `.clj-kondo/.cache` to `.gitignore`; commit
`.clj-kondo/config.edn` and any copied configs that the build needs.

`$(clojure -Spath)` assumes a `deps.edn` project. Leiningen projects use
`$(lein classpath)`, and shadow-cljs projects `npx shadow-cljs classpath`.
Without a cache, cross-namespace analysis reports false unresolved vars.

## Configuration

The project config is `.clj-kondo/config.edn`. Configs merge, later wins:

1. the home config, `~/.config/clj-kondo/config.edn`
2. `:config-paths` from the project config
3. the project config
4. `CLJ_KONDO_EXTRA_CONFIG_DIR`
5. the `--config` argument
6. namespace-local config

`^:replace` on a value replaces instead of merging it, which is how a project
opts out of the home config:

```clojure
{:config-paths ^:replace []}
```

Keep project rules in the project file. Do not put them in the home config,
where they silently apply to every repository.

### Linters

Enable or raise a linter per key. The defaults already warn on unused
bindings, duplicate requires, and redefined vars; optional linters such as
`:shadowed-var` stay off until a project asks for them:

```clojure
{:linters
 {:shadowed-var {:level :warning :exclude [ns]}}}
```

Do not restate linters that already warn. Fix a finding instead of lowering its
level, and remove the config once the code is clean.

### False positives

Scope the exception to the form or namespace that needs it:

```clojure
{:config-in-ns {my.generated.ns {:linters {:unresolved-symbol {:level :off}}}}
 :config-in-call {my.ns/with-foreign-body {:linters {:unused-binding {:level :off}}}}}
```

At the call site, a reader comment skips one expression without a config entry:

```clojure
#_{:clj-kondo/ignore [:invalid-arity]}
(inc 1 2 3)
```

`{:exclude-files "src/generated/.*\\.clj$"}` skips whole files. Prefer the
narrowest form: namespace, then call, then expression, then file, and never
disable a linter at the top level for the whole project.

### Macros

A macro clj-kondo does not know produces unresolved-symbol noise. Teach it the
closest built-in:

```clojure
{:lint-as {my.ns/with-transaction clojure.core/let}}
```

For a macro the project owns, attach the same information in metadata so it
travels with the definition:

```clojure
(defmacro with-foo
  {:clj-kondo/lint-as 'clojure.core/let}
  [bindings & body]
  `(let [~@bindings] ~@body))
```

For analysis that `:lint-as` cannot express, write a hook; keep the hook file
with the project config, register it under `:hooks`, and remember that it is
code: pin it with the project and test it when the macro changes.

### Dialects

clj-kondo models `.clj`, `.cljs`, `.cljc`, and `.edn`. It lints other
extensions in Clojure mode, which catches structural errors but not host
interop, so expect false positives in `.cljx`, `.cljr`, `.bb`, `.cljd`,
`.clje`, `.jank`, `.lg`, and `.lpy`.

In a `.cljc` file all reader-conditional branches are linted by default. To
lint one dialect, narrow the features:

```clojure
{:cljc {:features [:cljs]}}
```

Use `^{:clj-kondo/lang :cljs}` on a single expression that is written for the
other platform. The extension map and dialect rules live in `clojure-style`.

## Verify

```bash
clj-kondo --lint src test                  # findings are real errors
clj-kondo --lint src test --fail-level error
git diff --stat .clj-kondo                 # only intended config changed
```

Rerun after the dependency cache is refreshed; a stale cache is the common
cause of a sudden wave of unresolved symbols.
