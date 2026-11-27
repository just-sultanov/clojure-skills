# NOTICE

clojure-tooling

This skill adapts documentation from three tool repositories and is licensed
under the Eclipse Public License 1.0 and the MIT License (EPL-1.0 AND MIT).
The full license texts are in [LICENSE](LICENSE) next to this file.

## weavejester/cljfmt

- Upstream: weavejester/cljfmt
- Source: <https://github.com/weavejester/cljfmt>
- Author: James Reeves and contributors
- License: EPL-1.0
- Pinned revision: 3488ca7972b56f0ce12954a1fb589d404c56f011 (2026-10-22)

## clj-kondo/clj-kondo

- Upstream: clj-kondo/clj-kondo
- Source: <https://github.com/clj-kondo/clj-kondo>
- Author: Michiel Borkent and contributors
- License: EPL-1.0
- Pinned revision: f6e3584038ce0c5a69c82cf8b728161a03ba127a (2026-11-26)

## clojure-lsp/clojure-lsp

- Upstream: clojure-lsp/clojure-lsp
- Source: <https://github.com/clojure-lsp/clojure-lsp>
- Author: clojure-lsp maintainers
- License: MIT
- Pinned revision: dcb0577d2cac5970d8a50780074b3ecb6956a88e (2026-11-26)

Adaptations: Copyright 2026 Ilshat Sultanov.

Changes: the cljfmt README, configuration keys, and indentation guide; the
clj-kondo configuration, linter, editor, and CI documentation; and the
clojure-lsp features, settings, and client documentation were condensed into
one workflow, one checklist, and four topic references. Prose was rewritten as
imperative instructions for coding agents and examples were shortened. The
baseline `.cljfmt.edn` asset was written for `clojure-style` and moved here
under EPL-1.0; tags released before the move keep their CC BY 3.0 copy.

The full upstream change log is in the repository
[NOTICE.md](https://github.com/just-sultanov/clojure-skills/blob/main/NOTICE.md).

This is a community project. It is not affiliated with, endorsed by, or
maintained by the maintainers of cljfmt, clj-kondo, clojure-lsp, or Clojure.
"Clojure" is used descriptively to refer to the programming language.
