# SCI limits

What changes because Babashka runs on sci and GraalVM instead of the JVM.
Feature gates are in [builtins.md](builtins.md); the version gate is in
[bb-edn.md](bb-edn.md).

## Runtime

Babashka runs on sci, an interpreter, and is compiled to a native binary with
GraalVM. The data types and most core functions match Clojure, but the runtime
is not the JVM:

- Only a pre-selected set of Java classes exists. You cannot add a Java class
  or a Java library at runtime.
- Loops and tight numeric code are slower than compiled JVM Clojure.
- `pmap` and `future` work. Do not assume other JVM concurrency primitives
  beyond the namespaces the binary actually ships.

## Language limits

- `deftype` is limited to protocols, `Object`, and `IPersistentMap`;
  `definterface` is unsupported; `defprotocol` and `defrecord` are implemented
  with multimethods and maps; `reify` handles one class at a time.

## Version

`clojure-version` reports the SCI version, such as `1.12.7-SCI`; it is not the
JVM project's Clojure version, and `bb describe` does not report it. Gate the
runtime with `:min-bb-version` in [bb-edn.md](bb-edn.md), not a guessed
language version.
