# NOTICE

clojure-deps

This skill adapts documentation published by the Clojure project and is
licensed under the Eclipse Public License 1.0 (EPL-1.0). The full license text
is in [LICENSE](LICENSE) next to this file.

## clojure/clojure-site

- Upstream: clojure/clojure-site
- Source: <https://github.com/clojure/clojure-site>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 77e531adf53efecd26f823817acaf30e234b93a6 (2026-12-04)

## clojure/tools.deps

- Upstream: clojure/tools.deps
- Source: <https://github.com/clojure/tools.deps>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 7f0f8ac91d69103130e4a89a34a80a9ebdf0526b (2026-12-03)

## clojure/tools.build

- Upstream: clojure/tools.build
- Source: <https://github.com/clojure/tools.build>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: aef6defb060f73940d283e521b1379c05f414265 (2026-05-28)

## clojure/clojure

- Upstream: clojure/clojure
- Source: <https://github.com/clojure/clojure>
- Author: Rich Hickey and contributors
- License: EPL-1.0
- Pinned revision: fa861c4ea728b99cdd8daee82de3ae7bb8dfea77 (2026-12-04)

Adaptations: Copyright 2026 Ilshat Sultanov.

Changes: the deps and CLI guide, the CLI, `deps.edn`, and tools.build
references, the tools.deps README and API docstrings, and the tools.build
README and task docstrings were condensed into one workflow, one checklist,
and five topic references. Prose was rewritten as imperative instructions for
coding agents and examples were shortened. The examples use the current exec
modes (`-M`, `-X`, `-T`) and current alias keys. The `-A` rule states the
current CLI behavior: aliases apply in every mode, `-A` is the only exec
opt the REPL takes, and `:main-opts` in an `-A` alias run as a deprecated
main, which the upstream reference does not mention; it also documents the
deprecated `:deps`/`:paths` synonyms without a warning.
The `invoke-tool` options and
behavior come from the `clojure.tools.deps.interop` docstring and the function
execution protocol; the 1.12 gate belongs to `clojure-versions`.

The full upstream change log is in the repository
[NOTICE.md](https://github.com/just-sultanov/clojure-skills/blob/main/NOTICE.md).

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team or Cognitect. "Clojure" is used
descriptively to refer to the programming language.
