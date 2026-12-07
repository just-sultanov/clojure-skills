# NOTICE

clojure-versions

This skill adapts documentation published by the Clojure project and is
licensed under the Eclipse Public License 1.0 (EPL-1.0). The full license text
is in [LICENSE](LICENSE) next to this file.

## clojure/clojure-site

- Upstream: clojure/clojure-site
- Source: <https://github.com/clojure/clojure-site>
- Author: Rich Hickey, Alex Miller, and contributors
- License: EPL-1.0
- Pinned revision: 77e531adf53efecd26f823817acaf30e234b93a6 (2026-12-04)

## clojure/clojure

- Upstream: clojure/clojure
- Source: <https://github.com/clojure/clojure>
- Author: Rich Hickey and contributors
- License: EPL-1.0
- Pinned revision: fa861c4ea728b99cdd8daee82de3ae7bb8dfea77 (2026-12-04)

Adaptations: Copyright 2026 Ilshat Sultanov.

Changes: the reference pages for Java interop, destructuring, and special
forms, the 1.12.x and 1.13 alpha release posts, and the change log entries for
1.11.0 through 1.12.8 were condensed into one matrix and six topic references.
Prose was rewritten as imperative instructions for coding agents; examples were
shortened and re-verified against Clojure 1.12.8 and 1.13.0-alpha12. Alpha12's
`assoc-some` and `regex?` are covered in the core additions reference, along
with the widened `subs`, `clojure.java.io`, and `vector-of` support. The
serialization reference follows 1.12.8: writing a function is always allowed,
deserialization is gated by `*deserialize-code*` (default false), and the
removed `clojure.serializable.fns` property is not taught. The destructuring
reference omits `:defaults`, which the upstream page still shows and alpha9
removed.

The full upstream change log is in the repository
[NOTICE.md](https://github.com/just-sultanov/clojure-skills/blob/main/NOTICE.md).

This is a community project. It is not affiliated with, endorsed by, or
maintained by the Clojure core team or Cognitect. "Clojure" is used
descriptively to refer to the programming language.
