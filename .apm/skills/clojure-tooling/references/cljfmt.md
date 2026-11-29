# cljfmt

Detects and fixes formatting errors. Its defaults follow the community style
guide, so a project normally needs only the baseline
[`cljfmt.edn`](../assets/cljfmt.edn) and a small set of extra indents.

## Commands

```bash
cljfmt check .            # report errors below the current directory
cljfmt fix .              # rewrite files in place
cljfmt check src test     # limit to the paths you changed
cljfmt check -            # read STDIN, write STDOUT
```

`check` exits non-zero on a finding; `fix` rewrites and exits zero. Without a
path argument both use the `:paths` default: `src`, `test`, and `project.clj`.
Paths passed on the command line replace that default, so `cljfmt check .`
covers everything below the working directory.

## Install

Pin cljfmt. The tool alias is the reproducible channel for a project and CI:
it pins the coordinate in `deps.edn` and runs with its own classpath, so no
global install is involved.

```clojure
{:aliases
 {:cljfmt {:deps {dev.weavejester/cljfmt {:mvn/version "0.16.6"}}
           :ns-default cljfmt.tool}}}
```

```bash
clj -T:cljfmt check
clj -T:cljfmt fix
```

Do not install a tool by name in CI; `clojure-deps` explains why an installed
tool mutates user config and makes the run order-dependent. Homebrew's
`weavejester/brew/cljfmt` is a local convenience, but it moves with the latest
release, so it cannot be the version a CI check compares against.
`0.16.6` is the release these notes were read from; a newer tag keeps the same
commands. Leiningen projects add `dev.weavejester/lein-cljfmt` and run
`lein cljfmt check`. Babashka projects declare `dev.weavejester/cljfmt` in
`bb.edn` and call `cljfmt.tool/check`.

Alias precedence and the difference between `-M`, `-X`, and `-T` belong to
`clojure-deps`; this skill only needs the recipe. The alias is what keeps the
tool version the same on every machine and in CI.

## Configuration

cljfmt looks for a config file in the current and parent directories, in this
order:

- `.cljfmt.edn`
- `cljfmt.edn`

A `.cljfmt.clj` or `cljfmt.clj` file is read only with
`--read-clj-config-files`, because it executes code; cljfmt warns and falls
back to the `.edn` files when the flag is absent. Keep the config in EDN.

The baseline asset sets three keys:

| Key                                | cljfmt default | Baseline value | Why set it                                                       |
| ---------------------------------- | -------------- | -------------- | ---------------------------------------------------------------- |
| `:function-arguments-indentation`  | `:community`   | `:community`   | one space before arguments; kept explicit so a change is visible |
| `:sort-ns-references?`             | `false`        | `true`         | sorts `:require`, `:import`, and `:refer` in `ns` forms          |
| `:normalize-newlines-at-file-end?` | `false`        | `true`         | guarantees exactly one final newline                             |

The baseline value is what copying the asset writes, not cljfmt's default.

Copy the asset as `.cljfmt.edn` and keep the project's own keys beside these;
do not replace a project file with it.

### Indentation

`:extra-indents` **appends** to the default indent rules; `:indents`
**replaces** all of them. Use `:extra-indents` unless the project defines its
whole indentation model.

```edn
{:extra-indents {when [[:block 1]]
                 #re "^with-" [[:inner 0]]
                 [com.example #re "^foo"] [[:inner 0]]}}
```

A vector key such as `[com.example #re "^foo"]` matches a qualified var. In an
EDN file a regex is written `#re "..."`, not as a `#"..."` literal, which EDN
does not read. Confirm the rule against a real form with `cljfmt fix -` on a
snippet before adding it project-wide.

Indent rules are `[:default]`, `[:inner depth]`, and `[:block depth]`; a
sequence of rules applies to successive forms. The full grammar and recipes
are in the upstream indentation guide linked from the cljfmt README.

### Alignment

Two options preserve or create column alignment:

- `:remove-multiple-non-indenting-spaces?` defaults to `false`. Leave it off
  when the project aligns map keys or `let` bindings; enabling it removes that
  padding.
- `:align-map-columns?` and `:align-form-columns?` default to `false` and are
  experimental. Enable them only when the project already aligns, and pair
  them with `:max-column-alignment-gap` so one long key does not pad the whole
  map.

### Files and dialects

The default `:file-pattern` is `#"\.(?:clj[csx]?|bb)$"`, covering `.clj`,
`.cljs`, `.cljc`, `.cljx`, and `.bb`. To format `.cljr`, `.cljd`, `.clje`,
`.jank`, `.lg`, or `.lpy`, pass the files explicitly or widen the pattern:

```edn
{:file-pattern #re "\\.(?:clj[csx]?|cljr|bb|cljd|clje|jank|lg|lpy)$"}
```

Widen the pattern only after cljfmt parses the dialect: host-specific reader
forms can fail, and a failing file blocks the whole run. The extension map is
in the `clojure-style` dialect reference.

`:parallel?` defaults to `false`; enable it only when the project's file count
makes a serial run slow, since parallel output interleaves.

## Verify

```bash
cljfmt check .                      # non-zero while findings remain
cljfmt fix . && cljfmt check .      # zero after a clean rewrite
git diff --stat                     # only the files you meant to touch
```

A formatter that reflows unrelated files has a config problem, not a code
problem: check `:paths`, `:file-pattern`, and the indent rules before
committing the diff.
