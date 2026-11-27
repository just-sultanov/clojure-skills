# Function serialization

Clojure 1.12.7 disables function serialization and deserialization by default.
The change is security-relevant and can break a working system on a patch
upgrade.

## What changed

Reading Java-serialized data from an untrusted stream is unsafe, and a Clojure
function class could be used to run arbitrary code on deserialization
(GHSA-x4c4-68gp-vrhc, CLJ-2993). From 1.12.7 a function throws
`java.io.NotSerializableException` when written or read through Java
serialization.

```clojure
(try
  (let [b (java.io.ByteArrayOutputStream.)]
    (.writeObject (java.io.ObjectOutputStream. b) inc))
  (catch Throwable e (.getName (class e))))
;; "java.io.NotSerializableException"
```

The opt-out is a system property:

```bash
-Dclojure.serializable.fns=true
```

Data is untouched: vectors, maps, sets, keywords, and records still serialize.
Only functions changed, so a cache of plain data keeps working.

The direction was visible before 1.12.7. 1.12.2 stopped serializing `IFn`
inside a `LazySeq` and made serialized `iterate` throw; 1.12.6 made
`FnLoaderThunk` throw.

## Audit

Search for Java serialization of anything that can reach a function:

- `ObjectOutputStream`, `writeObject`, `readObject`, and `Serializable`
  wrappers.
- Session replication, HTTP session stores, and distributed caches that
  replicate values.
- Queues, actors, and RMI calls that carry a closure instead of data.
- Test fixtures that round-trip a value through `ObjectOutputStream`.

A grep for `writeObject` and `readObject` is the quick pass; a function hidden
inside a map or a record is the case grep misses.

## Fix order

1. Stop serializing the function: store data and rebuild the function on the
   other side. This is the fix that keeps the security gain.
2. Change the transport to a data format — EDN, Transit, JSON — when the
   stream is a protocol rather than a Java object graph.
3. Set `clojure.serializable.fns=true` only in a context whose input is already
   trusted, and never for the whole JVM. A global flag restores the
   vulnerability for every stream in the process.

## Verify

Write a function through `ObjectOutputStream` and confirm it throws, then
confirm the property re-enables it in a scratch JVM:

```bash
clojure -J-Dclojure.serializable.fns=true -M -e \
  '(let [b (java.io.ByteArrayOutputStream.)]
     (.writeObject (java.io.ObjectOutputStream. b) inc))'
```

Done when the application's own round-trip path is tested with the default
settings, not only with the opt-out.
