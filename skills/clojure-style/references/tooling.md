# Tooling

Formatters and linters that enforce this guide. They catch what review misses;
they do not replace the layout and idiom rules.

## Order of operations

1. Format the files you changed.
2. Lint them.
3. Review the resulting diff; formatters can reflow more than expected.

Never run a formatter across the whole repository as part of an unrelated
change.

## cljfmt

cljfmt's defaults are based on this guide.

```bash
cljfmt check .        # report formatting errors below the current directory
cljfmt fix .          # rewrite files in place
cljfmt check src test # limit to paths
```

Install options: a standalone binary, `brew install weavejester/brew/cljfmt`,
or the Clojure CLI tool and Leiningen plugin described in the
[cljfmt README](https://github.com/weavejester/cljfmt). Once installed as a
tool, run `clj -Tcljfmt check`.

A baseline `.cljfmt.edn` is provided in
[`assets/cljfmt.edn`](../assets/cljfmt.edn):

```clojure
{:function-arguments-indentation :community
 :sort-ns-references? true
 :normalize-newlines-at-file-end? true}
```

The first key keeps the one-space argument rule; the second sorts `ns`
references; the third guarantees a final newline. Add project-specific
indentation with `:extra-indents` rather than replacing the defaults.

Do not enable `:remove-multiple-non-indenting-spaces?` if the project aligns
map keys or `let` bindings into columns; it removes that padding.

### Other dialects

cljfmt's default `:file-pattern` is `#"\.(?:clj[csx]?|bb)$"`, so it finds
`.clj`, `.cljs`, `.cljc`, `.cljx`, and `.bb`. To format `.cljr`, `.cljd`,
`.clje`, `.jank`, `.lg`, or `.lpy`, pass the files explicitly or widen the
pattern:

```clojure
{:file-pattern #re "\\.(?:clj[csx]?|cljr|bb|cljd|clje|jank|lg|lpy)$"}
```

In `.cljfmt.edn`, use the `#re` tag; a `#"..."` regex literal is Clojure
source, not EDN. Confirm that cljfmt parses the dialect before adding it to a
project-wide pattern; host-specific reader forms may fail. See
[dialects.md](dialects.md) for the extension map.

## clj-kondo

clj-kondo's default linters already encode many rules from this guide.

```bash
clj-kondo --lint src test
clj-kondo --lint src --reporter text
```

Use the project's existing `.clj-kondo/config.edn`; do not add a config just to
restate defaults. If a finding is a false positive, scope the exclusion to the
form or path rather than lowering the linter for the whole project.

Useful linters when a project wants a stricter baseline:

```clojure
{:linters
 {:unused-binding {:level :warning}
  :shadowed-var {:level :warning}
  :redundant-do {:level :warning}
  :redundant-let {:level :warning}
  :misplaced-docstring {:level :warning}}}
```

Duplicate imports, unused namespaces, and redefined vars are enabled by
default; fix them instead of suppressing them.

By default, clj-kondo selects a dialect from `.clj`, `.cljs`, `.cljc`, and
`.edn`, and lints every other extension in Clojure mode. That catches
structural errors in `.cljx`, `.cljr`, `.bb`, `.cljd`, `.clje`, `.jank`,
`.lg`, and `.lpy` files, but it does not model their host interop. Expect
false positives around host calls; scope exclusions per project instead of
disabling the linter.

`clojure-lsp` wraps both tools in editors:

```bash
clojure-lsp diagnostics
clojure-lsp format
```

## Editor baseline

An `.editorconfig` keeps the mechanical rules out of review:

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
not source, so it does not belong in the pattern.

## CI

Run both checks on every pull request, after formatting:

```yaml
- run: cljfmt check .
- run: clj-kondo --lint src test
```

A CI failure should point at a file and line; if the tool only reports a
summary, rerun it locally with paths narrowed to the changed files.
