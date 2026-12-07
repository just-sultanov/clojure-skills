# NOTICE

clojure-skills
Copyright 2026 Ilshat Sultanov

This repository is licensed under the Apache License 2.0; see [LICENSE](LICENSE).
A skill that is not Apache-2.0 carries its own license: `SKILL.md` declares it,
and the license text sits in a `LICENSE` file next to that skill. Currently
`clojure-style` is licensed under CC BY 3.0, `clojure-versions`,
`clojure-deps`, and `clojure-repl` under EPL-1.0, `clojure-testing` under
CC BY 3.0, EPL-1.0, and EPL-2.0, `clojure-babashka` under
EPL-1.0 AND CC-BY-SA-4.0 AND MIT, and `clojure-tooling` under EPL-1.0 AND MIT;
see
[.apm/skills/clojure-style/LICENSE](.apm/skills/clojure-style/LICENSE),
[.apm/skills/clojure-versions/LICENSE](.apm/skills/clojure-versions/LICENSE),
[.apm/skills/clojure-deps/LICENSE](.apm/skills/clojure-deps/LICENSE),
[.apm/skills/clojure-repl/LICENSE](.apm/skills/clojure-repl/LICENSE),
[.apm/skills/clojure-testing/LICENSE](.apm/skills/clojure-testing/LICENSE),
[.apm/skills/clojure-babashka/LICENSE](.apm/skills/clojure-babashka/LICENSE),
and
[.apm/skills/clojure-tooling/LICENSE](.apm/skills/clojure-tooling/LICENSE).

This file is the aggregate change log. Adaptations: Copyright © 2026-present
Ilshat Sultanov. Each adapted skill also carries its own `NOTICE.md` with the
pinned revisions and the change summary that travel with installed copies.

## clojure-style

The `clojure-style` skill is adapted from **The Clojure Style Guide**.

### bbatsov/clojure-style-guide

- Upstream: bbatsov/clojure-style-guide
- Source: <https://github.com/bbatsov/clojure-style-guide>
- Canonical: <https://guide.clojure.style>
- Author: Bozhidar Batsov and contributors
- License: CC-BY-3.0
- Pinned revision: 4e097fe6f6895e21f0ea263df704d4863f3b2837 (2026-11-27)

### Changes

The guide was condensed and reorganised for coding agents:

- Rules were grouped into topic references under
  `.apm/skills/clojure-style/references/`.
- Prose was rewritten as imperative instructions; examples were shortened.
- A workflow, review checklist, and replacement table were added.
- New material covers dialect file-extension guidance.
- A `Related skills` section and a scope note point at `clojure-versions` for
  the 1.12 interop and 1.13 alpha destructuring this skill does not cover, and at
  `clojure-tooling` for tool setup and execution.
- The privacy guidance was removed when the upstream removed its two
  private-var sections in the pinned revision.

No rule was changed except where the guide itself removed one. Where this
repository adds guidance that is not in the guide (dialect handling), the
reference says so.

The tooling notes and the baseline `.cljfmt.edn` asset that this skill carried
until 0.4.0 moved to `clojure-tooling` and are licensed there under EPL-1.0.
Tags released before the move keep the CC BY 3.0 copies.

The pinned revision removes the "Private" and "Access Private Var" sections
from `README.adoc`; this skill's adapted privacy block was removed with them.
Earlier upstream commits between the previous pin and this one touch only CI
and the site workflow.

The testing rules that this skill carried until 0.10.0 moved to
`clojure-testing` and are licensed there under CC BY 3.0; tags released
before the move keep them under this skill.

A copy of the attribution and the pinned revision travel with the skill in
[.apm/skills/clojure-style/NOTICE.md](.apm/skills/clojure-style/NOTICE.md), so
installed and packed copies keep them.

## clojure-versions

The `clojure-versions` skill is adapted from the Clojure reference pages, the
Clojure release posts, and the Clojure change log. It is licensed under
EPL 1.0.

### clojure/clojure-site

- Upstream: clojure/clojure-site
- Source: <https://github.com/clojure/clojure-site>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 77e531adf53efecd26f823817acaf30e234b93a6 (2026-12-04)

### clojure/clojure

- Upstream: clojure/clojure
- Source: <https://github.com/clojure/clojure>
- Author: Rich Hickey and contributors
- License: EPL-1.0
- Pinned revision: fa861c4ea728b99cdd8daee82de3ae7bb8dfea77 (2026-12-04)

### Changes

The upstream pages and posts were condensed into one skill for coding agents:

- The version story is a matrix with one row per form, its first release, its
  status, and the change log entry or post it came from.
- Java interop, destructuring, core additions, migration, the Java baseline,
  serialization, and verification each have one reference file.
- Prose was rewritten as imperative instructions and every example was
  re-verified against Clojure 1.12.8 and 1.13.0-alpha12.
- Alpha12's `assoc-some` and `regex?` are covered in the core additions
  reference, along with the widened `subs`, `clojure.java.io`, and `vector-of`
  support.
- The serialization reference follows 1.12.8: writing a function is always
  allowed, deserialization is gated by `*deserialize-code*` (default false),
  and the removed `clojure.serializable.fns` property is not taught.
- `:defaults` is omitted: the upstream destructuring page still shows it, and
  Clojure 1.13.0-alpha9 removed it.

## clojure-tooling

The `clojure-tooling` skill is adapted from the cljfmt, clj-kondo, and
clojure-lsp documentation. It is licensed under EPL 1.0 and MIT. Its workflow,
checklist, and baseline asset were original to this package and moved here
from `clojure-style`.

### weavejester/cljfmt

- Upstream: weavejester/cljfmt
- Source: <https://github.com/weavejester/cljfmt>
- Author: James Reeves and contributors
- License: EPL-1.0
- Pinned revision: 3488ca7972b56f0ce12954a1fb589d404c56f011 (2026-10-22)

### clj-kondo/clj-kondo

- Upstream: clj-kondo/clj-kondo
- Source: <https://github.com/clj-kondo/clj-kondo>
- Author: Michiel Borkent and contributors
- License: EPL-1.0
- Pinned revision: e806fed501c63f3f7b338457bd2a8b957a3d1b0e (2026-12-05)

### clojure-lsp/clojure-lsp

- Upstream: clojure-lsp/clojure-lsp
- Source: <https://github.com/clojure-lsp/clojure-lsp>
- Author: clojure-lsp maintainers
- License: MIT
- Pinned revision: a194f233437a4f1374bd49cb6358d91847e19f38 (2026-12-05)

### Changes

The upstream documentation was condensed into one skill for coding agents:

- cljfmt, clj-kondo, the editor and clojure-lsp, and CI each have one
  reference file.
- Prose was rewritten as imperative instructions; examples were shortened and
  every command was checked against the pinned revision.
- The `.cljfmt.edn` asset and the tooling notes moved from `clojure-style`
  under CC BY 3.0 and are EPL-1.0 here; the move is recorded in the 0.4.0
  changelog.

## clojure-deps

The `clojure-deps` skill is adapted from the Clojure deps and CLI
documentation, the `tools.deps` and `tools.build` repositories, and the
`clojure.tools.deps.interop` docstring. It is licensed under EPL 1.0.

### clojure/clojure-site

- Upstream: clojure/clojure-site
- Source: <https://github.com/clojure/clojure-site>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 77e531adf53efecd26f823817acaf30e234b93a6 (2026-12-04)

### clojure/tools.deps

- Upstream: clojure/tools.deps
- Source: <https://github.com/clojure/tools.deps>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 7f0f8ac91d69103130e4a89a34a80a9ebdf0526b (2026-12-03)

### clojure/tools.build

- Upstream: clojure/tools.build
- Source: <https://github.com/clojure/tools.build>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: aef6defb060f73940d283e521b1379c05f414265 (2026-05-28)

### clojure/clojure

- Upstream: clojure/clojure
- Source: <https://github.com/clojure/clojure>
- Author: Rich Hickey and contributors
- License: EPL-1.0
- Pinned revision: fa861c4ea728b99cdd8daee82de3ae7bb8dfea77 (2026-12-04)

### Changes

The upstream documentation was condensed into one skill for coding agents:

- Coordinates, aliases, and procurer settings; CLI sources, exec modes, and
  options; tools and `invoke-tool`; `tools.build`; and troubleshooting each
  have one reference file.
- Prose was rewritten as imperative instructions; examples were shortened and
  the commands checked against the pinned revisions.
- The examples use the current exec modes (`-M`, `-X`, `-T`). The `-A` rule
  states the current CLI behavior, including the deprecated main that
  `:main-opts` in an `-A` alias runs, which the upstream reference does not
  mention; the deprecated `:deps`/`:paths` synonyms, documented upstream
  without a warning, were not carried over.
- `invoke-tool` is documented with its 1.12 gate; the version fact lives in
  `clojure-versions`.

## clojure-repl

The `clojure-repl` skill is adapted from the Clojure REPL guide, the REPL and
main reference, and the Clojure REPL sources. It is licensed under EPL 1.0.

### clojure/clojure-site

- Upstream: clojure/clojure-site
- Source: <https://github.com/clojure/clojure-site>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 77e531adf53efecd26f823817acaf30e234b93a6 (2026-12-04)

### clojure/clojure

- Upstream: clojure/clojure
- Source: <https://github.com/clojure/clojure>
- Author: Rich Hickey and contributors
- License: EPL-1.0
- Pinned revision: fa861c4ea728b99cdd8daee82de3ae7bb8dfea77 (2026-12-04)

### Changes

The upstream guide and sources were condensed into one skill for coding
agents:

- Starting and attaching, reloading, inspecting, adding a library, and
  debugging each have one reference file.
- Prose was rewritten as imperative instructions; examples were shortened and
  run on Clojure 1.12.7 with CLI 1.12.7.1681.
- nREPL and editor integrations are out of scope; the skill drives
  `clojure.main` and the socket REPL.
- The 1.12 gate for `add-lib` and the 1.12.7–1.12.8 serialization controls
  are named in one line each; the version facts live in `clojure-versions`.

## clojure-babashka

The `clojure-babashka` skill is adapted from the Babashka repository, the
Babashka book, and the `babashka.cli` and `babashka.http-client`
documentation. It is licensed under EPL 1.0, CC BY-SA 4.0, and MIT.

### babashka/babashka

- Upstream: babashka/babashka
- Source: <https://github.com/babashka/babashka>
- Author: Michiel Borkent and contributors
- License: EPL-1.0
- Pinned revision: 1dbadd9f0f565892fbd72e91d7278219d2516b09 (2026-12-06)

### babashka/book

- Upstream: babashka/book
- Source: <https://github.com/babashka/book>
- Author: Michiel Borkent and contributors
- License: CC-BY-SA-4.0
- Pinned revision: a53c083c0fcf5a6e83dc57fa0c5028b7d373f6d3 (2026-11-16)

### babashka/cli

- Upstream: babashka/cli
- Source: <https://github.com/babashka/cli>
- Author: Michiel Borkent and contributors
- License: MIT
- Pinned revision: d8b3ac6360610499a6e3ba612796376376a26d76 (2026-11-09)

### babashka/http-client

- Upstream: babashka/http-client
- Source: <https://github.com/babashka/http-client>
- Author: Michiel Borkent and contributors
- License: MIT
- Pinned revision: 2940df9fe37b0fe75c7b7cd88b1a4bbb285faeba (2026-10-25)

### Changes

The upstream README, CLI help, repository documentation, the book's usage,
`bb.edn`, task runner, libraries, pods, and differences chapters, and the
`babashka.cli` and `babashka.http-client` README/API pages were condensed into
one skill for coding agents:

- Running and packaging, built-in namespaces, `bb.edn`, tasks, files, child
  processes, HTTP, data formats, CLI arguments, testing, and pods each have one
  reference file.
- Prose was rewritten as imperative instructions; examples were shortened and
  checked against Babashka 1.13.230.
- The built-in inventory and the `user` aliases come from the book's libraries
  chapter; the `bb describe` feature flags and the `:reload` override rule were
  added because the installed binary, not the version number, decides what is
  available.
- The CLI and HTTP rules were checked against the versions shipped in
  Babashka 1.13.230: `babashka/cli` 0.12.92 and `babashka/http-client` 0.4.26.
- The book is CC BY-SA 4.0 and the two libraries are MIT, so the skill carries
  those licenses beside the EPL 1.0 text from the Babashka repository; the full
  texts are in
  [.apm/skills/clojure-babashka/LICENSE](.apm/skills/clojure-babashka/LICENSE).

## clojure-testing

The `clojure-testing` skill is adapted from the `clojure.test` sources, the
test.check, test-runner, kaocha, and lazytest documentation, and the testing
rules of the Clojure style guide. It is licensed under CC BY 3.0, EPL 1.0,
and EPL 2.0.

### clojure/clojure

- Upstream: clojure/clojure
- Source: <https://github.com/clojure/clojure>
- Author: Rich Hickey and contributors
- License: EPL-1.0
- Pinned revision: fa861c4ea728b99cdd8daee82de3ae7bb8dfea77 (2026-12-04)

### bbatsov/clojure-style-guide

- Upstream: bbatsov/clojure-style-guide
- Source: <https://github.com/bbatsov/clojure-style-guide>
- Canonical: <https://guide.clojure.style>
- Author: Bozhidar Batsov and contributors
- License: CC-BY-3.0
- Pinned revision: 4e097fe6f6895e21f0ea263df704d4863f3b2837 (2026-11-27)

### clojure/test.check

- Upstream: clojure/test.check
- Source: <https://github.com/clojure/test.check>
- Author: Rich Hickey, Reid Draper, and contributors
- License: EPL-1.0
- Pinned revision: 5ba3a25b60cf66ff531db8f44d89145abfacfa5c (2025-12-30)

### cognitect-labs/test-runner

- Upstream: cognitect-labs/test-runner
- Source: <https://github.com/cognitect-labs/test-runner>
- Author: Nu North America, Inc. and contributors
- License: EPL-2.0
- Pinned revision: 3f288f1f16d167723ad87cc35b1dfee3c1681e10 (2024-11-19)

### lambdaisland/kaocha

- Upstream: lambdaisland/kaocha
- Source: <https://github.com/lambdaisland/kaocha>
- Author: Arne Brasseur and contributors
- License: EPL-1.0
- Pinned revision: 8846f91c9bf4338c561ffb866b5a8890e22889cd (2025-10-09)

### NoahTheDuke/lazytest

- Upstream: NoahTheDuke/lazytest
- Source: <https://github.com/NoahTheDuke/lazytest>
- Author: Alessandra Sierra, Noah Bogart, and contributors
- License: EPL-1.0
- Pinned revision: 9313b032dbaae6162254c41e79e4273390c94db9 (2026-09-16)

### Changes

The upstream documentation and the guide's testing rules were condensed into
one skill for coding agents:

- Conventions, `clojure.test` mechanics, the cognitect and kaocha runners,
  lazytest, test.check properties, and failure diagnosis each have one
  reference file.
- Prose was rewritten as imperative instructions; the commands were checked
  against the pinned revisions, and `run-test` was verified against the
  `clojure.test` sources with its 1.11 `:added` metadata.
- The testing rules moved here from `clojure-style` at 0.10.0 and keep their
  CC BY 3.0 attribution; the general style rules stay in `clojure-style`.
- The property, fixture, and exit-code rules moved here from
  `clojure-babashka`'s testing reference, which now keeps only the `bb`
  specifics.
- kaocha's plugin material is limited to the plugins an agent configures, and
  lazytest's internals are out of scope.

## Status

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team, Cognitect, or the maintainers of any
upstream named here. "Clojure" is used descriptively to refer to the
programming language.
