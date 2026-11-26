# Dialects and file extensions

The style guide describes Clojure on the JVM. Most rules apply unchanged to
other Clojure-like dialects; Java interop and JVM-only namespaces do not. This
file maps dialects to extensions and marks where the rules stop transferring.

## Extensions

| Dialect       | Extensions               | Host                 | Note                                                            |
| ------------- | ------------------------ | -------------------- | --------------------------------------------------------------- |
| Clojure       | `.clj`, `.cljc`          | JVM                  | `.cljc` is shared with other implementations                    |
| ClojureScript | `.cljs`, `.cljc`         | JavaScript           | nbb runs `.cljs` on Node                                        |
| ClojureCLR    | `.clj`, `.cljc`, `.cljr` | .NET CLR             | `.cljr` is the `cljr` tool's extension for .NET-specific code   |
| Babashka      | `.bb`, `.clj`            | GraalVM native image | `bb.edn` holds tasks and dependencies; `:bb` reader conditional |
| ClojureDart   | `.cljd`                  | Dart and Flutter     |                                                                 |
| Clojerl       | `.clje`                  | Erlang VM            | Experimental                                                    |
| jank          | `.jank`                  | LLVM and C++         | Alpha                                                           |
| let-go        | `.lg`, `.lgb`            | Go                   | `.lgb` is compiled bytecode; `:lg` reader conditional           |
| Basilisp      | `.lpy`                   | Python 3             |                                                                 |
| cljx          | `.cljx`                  | JVM and JavaScript   | Deprecated; replaced by `.cljc` and reader conditionals in 1.7  |

`.cljc` is shared wherever reader conditionals are supported; the table lists
each dialect's own source extension.

ClojureCLR, Babashka, and nbb do not add a new surface syntax: they implement
or run Clojure or ClojureScript, so the same style rules apply. ClojureDart,
Clojerl, jank, let-go, and Basilisp add host interop and sometimes their own
core libraries. Ferret and ClojureC compile `.clj` sources and add no
extension of their own, so they need no row.

## What transfers

Layout, whitespace, naming, function shape, conditionals, collections,
threading, macros, docstrings, comments, and test structure are
dialect-independent. Apply them everywhere.

Reader conditionals are not universal. `.cljc` and dialect files may use `#?`
and `#?@` with the features the project declares — commonly `:clj`, `:cljs`,
`:bb`, and `:lg`. Use the project's feature set; do not invent one.

Keep one namespace per file and mirror the namespace in the path, as the
project already does. A dialect's extension changes the suffix, not the
mapping.

## What does not transfer

- **Java interop.** The sugared forms in [interop.md](interop.md) — `.method`,
  `Foo.`, `Math/pow`, and `:import` — are JVM syntax. On ClojureScript use
  `js/`, `.-field`, and `(.method ...)`; on ClojureCLR, ClojureDart, jank,
  Clojerl, let-go, and Basilisp follow the host's interop conventions and the
  project's existing call sites.
- **JVM-only namespaces and vars.** `clojure.math`, `clojure.java.io`,
  `clojure.lang.ExceptionInfo`, and `with-open` are JVM Clojure.
  ClojureScript uses `cljs.math` or `js/Math` and catches `js/Error` or
  `:default`; other dialects expose their host's standard library.
- **`ns` imports.** The `:import` clause in
  [namespaces.md](namespaces.md) is for JVM classes. ClojureScript,
  ClojureCLR, ClojureDart, jank, Clojerl, let-go, and Basilisp have their own
  module or host import forms.

When a rule names a Java class, a JVM namespace, or `with-open`, treat it as
JVM guidance. Do not rewrite a host call into Java syntax to satisfy the
replacement table.

## Tooling

Tools select a dialect by file extension. cljfmt's default pattern covers
`.clj`, `.cljs`, `.cljc`, `.cljx`, and `.bb`; by default clj-kondo understands
`.clj`, `.cljs`, `.cljc`, and `.edn` and lints other extensions in Clojure
mode. See
[tooling.md](tooling.md) for the pattern and the caveats.
