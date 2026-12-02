# NOTICE

clojure-babashka

This skill adapts the Babashka documentation, the Babashka book, and the
`babashka.cli` and `babashka.http-client` documentation and is licensed under
the Eclipse Public License 1.0, CC BY-SA 4.0, and MIT
(EPL-1.0 AND CC-BY-SA-4.0 AND MIT). The full license texts are in
[LICENSE](LICENSE) next to this file.

## babashka/babashka

- Upstream: babashka/babashka
- Source: <https://github.com/babashka/babashka>
- Author: Michiel Borkent and contributors
- License: EPL-1.0
- Pinned revision: eeddba4fe10ff53c2bc20b98d57ae8ed0e0eb40c (2026-11-30)

## babashka/book

- Upstream: babashka/book
- Source: <https://github.com/babashka/book>
- Author: Michiel Borkent and contributors
- License: CC-BY-SA-4.0
- Pinned revision: a53c083c0fcf5a6e83dc57fa0c5028b7d373f6d3 (2026-11-16)

## babashka/cli

- Upstream: babashka/cli
- Source: <https://github.com/babashka/cli>
- Author: Michiel Borkent and contributors
- License: MIT
- Pinned revision: d8b3ac6360610499a6e3ba612796376376a26d76 (2026-11-09)

## babashka/http-client

- Upstream: babashka/http-client
- Source: <https://github.com/babashka/http-client>
- Author: Michiel Borkent and contributors
- License: MIT
- Pinned revision: 2940df9fe37b0fe75c7b7cd88b1a4bbb285faeba (2026-10-25)

Adaptations: Copyright 2026 Ilshat Sultanov.

Changes: the Babashka README, CLI help, and repository documentation, the
book's usage, `bb.edn`, task runner, libraries, pods, and differences chapters,
and the `babashka.cli` and `babashka.http-client` README/API pages were
condensed into one workflow, one checklist, and topic references. Prose was
rewritten as imperative instructions for coding agents and examples were
shortened. The built-in namespace inventory, the `user` aliases, the
`bb describe` feature gates, and the `:reload` override rule come from the
book and were checked against Babashka 1.13.230. The CLI and HTTP rules were
checked against the versions shipped in that binary: `babashka/cli` 0.12.92
and `babashka/http-client` 0.4.26. The book is licensed CC BY-SA 4.0 and the
two libraries are MIT, so this skill is distributed under those licenses
alongside the EPL 1.0 text from the Babashka repository.

The full upstream change log is in the repository
[NOTICE.md](https://github.com/just-sultanov/clojure-skills/blob/main/NOTICE.md).

This is a community project. It is not affiliated with, endorsed by, or
maintained by Michiel Borkent or the Babashka maintainers. "Babashka" is used
descriptively to refer to the runtime.
