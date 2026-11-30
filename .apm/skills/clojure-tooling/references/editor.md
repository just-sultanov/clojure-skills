# Editor and clojure-lsp

The editor should read the same config files as the command line: `.cljfmt.edn`
for formatting and `.clj-kondo/config.edn` for diagnostics. Anything else is a
second source that drifts.

## clojure-lsp

clojure-lsp is the language server behind most Clojure editor support. It
wraps cljfmt for formatting and clj-kondo for diagnostics, adds navigation,
completion, refactors, and its own linters, and is configured once for every
client.

The CLI runs the same features without an editor:

```bash
clojure-lsp format --dry          # report what formatting would change
clojure-lsp format                # rewrite files
clojure-lsp clean-ns --dry        # unused requires, refers, and imports
clojure-lsp diagnostics           # all diagnostics for the project
clojure-lsp diagnostics --fail-level error
```

`--dry` reports the diff and writes nothing; use it locally or in a job that
only checks formatting. It does not replace the `cljfmt check` plus
`clj-kondo --lint` pair in [ci.md](ci.md): clojure-lsp embeds its own copies of
both tools. `--filenames` limits a command to named files, and `--project-root`
sets the root when the working directory is not the project.
`diagnostics --fail-level` accepts `warning` or `error`, which is how the exit
code is chosen.

## Settings

Project settings live in `.lsp/config.edn`; clojure-lsp searches from the
project root upward, so a parent directory can share settings. Global
settings live in `~/.config/clojure-lsp/config.edn`
(`$XDG_CONFIG_HOME/clojure-lsp/config.edn`); the legacy `~/.lsp/config.edn`
is still read but deprecated.

The settings this skill depends on keep the defaults:

```edn
{:cljfmt-config-path ".cljfmt.edn" ;; where formatting rules are read
 :cljfmt {}                        ;; inline rules only when no path is set
 :linters {:clj-kondo {:level :on}}
 :copy-kondo-configs? true}        ;; import configs from dependencies
```

- `:cljfmt-config-path` points at the project's cljfmt file; do not restate
  indent rules under `:cljfmt`, which is the inline fallback used only when no
  path is configured.
- `:linters` carries clj-kondo's level plus clojure-lsp's own linters. The
  built-in `clojure-lsp/unused-public-var` reports at `:info`;
  `different-aliases` and `cyclic-dependencies` are off by default.
- `:copy-kondo-configs? true` copies library configs from the classpath, the
  same thing `clj-kondo --copy-configs` does.
- `:source-paths` defaults to `#{"src" "test"}` and is auto-resolved for
  `deps.edn`, `project.clj`, and `bb.edn` projects.

Other settings are documented in the upstream settings reference linked from
the clojure-lsp README; change one only when the default is wrong for the
project, and record why.

## Editor clients

The client only transports LSP; behaviour comes from the server and the config
files. Common choices:

- Emacs: `lsp-mode` or `eglot` with the clojure-lsp server.
- VS Code: Calva, or the dedicated clojure-lsp extension.
- Vim and Neovim: the built-in LSP client or a clojure-lsp wrapper.
- IntelliJ: the clojure-lsp plugin.

Use one client per editor and let it start the configured server. Do not
install a second formatter or linter in the editor: two tools rewriting the
same buffer produce churn and hide the real diff.

## EditorConfig

`.editorconfig` is a specification, not a tool. Editors and some formatters
read it; cljfmt and clj-kondo do not enforce line length from it, so treat it
as the editor baseline:

```ini
root = true

[*.{clj,cljs,cljc,cljx,cljr,bb,cljd,clje,jank,lg,lpy,edn}]
charset = utf-8
end_of_line = lf
insert_final_newline = true
indent_style = space
indent_size = 2
trim_trailing_whitespace = true
max_line_length = 80
```

Drop extensions the project does not use. `.lgb` is compiled let-go bytecode,
not source, so it does not belong in the pattern. Keep the values identical to
the repository's own `.editorconfig` when the project has no independent
policy.

## Verify

```bash
clojure-lsp format --dry      # empty diff on a formatted tree
clojure-lsp diagnostics       # same findings as clj-kondo plus built-ins
git diff                      # editor and CLI produced the same result
```

The "same diff as `cljfmt fix`" comparison holds only when clojure-lsp embeds
the same cljfmt and clj-kondo versions the project pins for the command line.
Pin clojure-lsp too, and check its versions when an editor diff differs. If the
editor still disagrees, compare the config paths first: an editor-specific
formatter or a stale server workspace is the usual cause.
