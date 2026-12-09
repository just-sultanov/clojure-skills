# Version matrix

The record of which release first has a form, its status, and where the claim
comes from. Gate every form against this file; re-read the source before
disputing a row.

`Source` names either the upstream Clojure change log, `changes.md` in
[clojure/clojure](https://github.com/clojure/clojure) at the revision pinned in
[NOTICE.md](../NOTICE.md), or a release post. Read the pinned revision, not
`main`.

## How to read a row

- `Since` is the first release that has the form, not the release you use.
- `stable` means a shipped release. `alpha` means a 1.13 alpha: the form can
  change or disappear before 1.13.0 ships. `removed` means a later alpha
  dropped it. `superseded` means a later patch replaced the behavior; the row
  records what that release did.
- A 1.13 row names the alpha that introduced the form. Re-check it against the
  newest alpha before relying on it.
- The matrix starts at 1.11.0, the oldest line worth a new project; anything
  older is outside this skill.

## 1.11.0 — 2022-03-22

| Form                                                        | Since  | Status | Source       |
| ----------------------------------------------------------- | ------ | ------ | ------------ |
| `clojure.math` plus `abs`, `NaN?`, `infinite?`              | 1.11.0 | stable | `changes.md` |
| `update-keys`, `update-vals`                                | 1.11.0 | stable | `changes.md` |
| `:as-alias` in `require`                                    | 1.11.0 | stable | `changes.md` |
| `parse-long`, `parse-double`, `parse-boolean`, `parse-uuid` | 1.11.0 | stable | `changes.md` |
| `random-uuid`                                               | 1.11.0 | stable | `changes.md` |
| `iteration`                                                 | 1.11.0 | stable | `changes.md` |
| Keyword-argument functions accept a trailing map            | 1.11.0 | stable | `changes.md` |

## 1.12.0 — 2024-09-05

| Form                                                                 | Since  | Status | Source       |
| -------------------------------------------------------------------- | ------ | ------ | ------------ |
| `Class/method`, `Class/.method`, `Class/new`                         | 1.12.0 | stable | `changes.md` |
| Qualified methods used as values (method values)                     | 1.12.0 | stable | `changes.md` |
| `:param-tags` metadata and the `^[tag ...]` reader form              | 1.12.0 | stable | `changes.md` |
| Array class symbols: `String/1`, `long/2`                            | 1.12.0 | stable | `changes.md` |
| Function-to-functional-interface conversion                          | 1.12.0 | stable | `changes.md` |
| `IDeref` implementations implement `Supplier`                        | 1.12.0 | stable | `changes.md` |
| `stream-seq!`, `stream-reduce!`, `stream-transduce!`, `stream-into!` | 1.12.0 | stable | `changes.md` |
| `clojure.java.process`                                               | 1.12.0 | stable | `changes.md` |
| `clojure.repl.deps/add-lib`, `add-libs`, `sync-deps`                 | 1.12.0 | stable | `changes.md` |
| `clojure.tools.deps.interop/invoke-tool`                             | 1.12.0 | stable | `changes.md` |
| `clojure.java.basis/current-basis`                                   | 1.12.0 | stable | 1.12 source  |
| `partitionv`, `partitionv-all`, `splitv-at`                          | 1.12.0 | stable | `changes.md` |
| `empty?` answers for any `counted?` collection                       | 1.12.0 | stable | `changes.md` |
| Interning a var over an existing one is rejected with a warning      | 1.12.0 | stable | `changes.md` |

## 1.12.7 — 2026-11-18

| Form                                                | Since  | Status     | Source      |
| --------------------------------------------------- | ------ | ---------- | ----------- |
| Function serialization and deserialization disabled | 1.12.7 | superseded | 1.12.7 post |

1.12.1 through 1.12.6 are fixes only: no new syntax, no changed default except
the earlier serialization tightening for `FnLoaderThunk` and `iterate`.
1.12.7 disabled both directions; 1.12.8 replaced that with a read-only gate.

## 1.12.8 — 2026-12-02

| Form                                                                          | Since  | Status | Source      |
| ----------------------------------------------------------------------------- | ------ | ------ | ----------- |
| Function serialization allowed; deserialization gated by `*deserialize-code*` | 1.12.8 | stable | 1.12.8 post |

`*deserialize-code*` defaults to false and is initialized from
`clojure.deserialize.code`. The 1.12.7 `clojure.serializable.fns` property is
gone. See [serialization.md](serialization.md).

## 1.13.0 alphas

| Form                                               | Since          | Status  | Source       |
| -------------------------------------------------- | -------------- | ------- | ------------ |
| `:keys!`, `:syms!`, `:strs!` checked destructuring | 1.13.0-alpha1  | alpha   | alpha1 post  |
| Keys after `&` in `:keys`/`:syms`/`:strs`          | 1.13.0-alpha1  | alpha   | alpha1 post  |
| `req!`                                             | 1.13.0-alpha1  | alpha   | alpha1 post  |
| `:select`                                          | 1.13.0-alpha3  | alpha   | alpha3 post  |
| `some-vals`                                        | 1.13.0-alpha4  | alpha   | alpha4 post  |
| `:defaults`                                        | 1.13.0-alpha4  | removed | alpha9 post  |
| Java 17 runtime and bytecode baseline              | 1.13.0-alpha5  | alpha   | alpha5 post  |
| `:all`                                             | 1.13.0-alpha6  | alpha   | alpha6 post  |
| `:missing`, `:excess`                              | 1.13.0-alpha7  | alpha   | alpha7 post  |
| `tap->`, `clojure.walk/transform-keys`             | 1.13.0-alpha7  | alpha   | alpha7 post  |
| `merge-deep`, `merge-deep-with`                    | 1.13.0-alpha8  | alpha   | alpha8 post  |
| `ExceptionInfo` in default imports                 | 1.13.0-alpha8  | alpha   | alpha8 post  |
| `selector`                                         | 1.13.0-alpha8  | alpha   | alpha8 post  |
| `:req!`                                            | 1.13.0-alpha10 | alpha   | alpha10 post |
| `:req!` fix for a nested map with `:missing`       | 1.13.0-alpha11 | alpha   | alpha11 post |
| `assoc-some`                                       | 1.13.0-alpha12 | alpha   | alpha12 post |
| `regex?`                                           | 1.13.0-alpha12 | alpha   | alpha12 post |
| `subs` accepts `CharSequence`                      | 1.13.0-alpha12 | alpha   | alpha12 post |
| `clojure.java.io` accepts `java.nio.file.Path`     | 1.13.0-alpha12 | alpha   | alpha12 post |
| `vector-of` supports `reduce-kv`                   | 1.13.0-alpha12 | alpha   | alpha12 post |

The current alpha is 1.13.0-alpha12. It adds two core functions,
`assoc-some` and `regex?`, widens `subs` to `CharSequence`,
`clojure.java.io` to `java.nio.file.Path`, and makes `vector-of` support
`reduce-kv`. Alpha2 was a build fix; alpha11 only fixed `:req!`. The alpha10
post also changed how a namespace-qualified `:namespaced/keys` directive treats
unqualified keywords, which matters when reading code written against earlier
alphas.

## Forms this skill does not teach

- `:defaults` — introduced in alpha4, removed in alpha9. Do not suggest it,
  even when an upstream page still shows it.
- Anything before 1.11.0, and ClojureScript- or Babashka-only features.

## Adding a release

A new release gets a matrix section here. A release that introduces a new
topic also gets a reference file, linked from `SKILL.md`; a patch release
usually needs only a row or a note. Keep `Since` and `Source` exact: the source
is the change log entry or the release post you read.

## Sources

- Clojure change log, 1.11.0 through 1.12.8:
  <https://github.com/clojure/clojure/blob/master/changes.md>
- `clojure.java.basis` in 1.12.0:
  <https://github.com/clojure/clojure/blob/clojure-1.12.0/src/clj/clojure/java/basis.clj>
- Clojure 1.11.0: <https://clojure.org/news/2022/03/22/clojure-1-11-0>
- Clojure 1.12.0: <https://clojure.org/news/2024/09/05/clojure-1-12-0>
- Clojure 1.12.7: <https://clojure.org/news/2026/11/18/clojure-1-12-7>
- Clojure 1.12.8: <https://clojure.org/news/2026/12/02/clojure-1-12-8>
- Clojure 1.13 alphas: <https://clojure.org/news/2026/07/02/clojure-1-13-alpha1>
  through <https://clojure.org/news/2026/12/04/clojure-1-13-alpha12>
