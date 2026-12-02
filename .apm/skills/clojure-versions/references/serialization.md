# Function serialization

Java serialization of Clojure functions: what 1.12.8 allows, how to audit a
round trip, and how to gate the one read path that must accept code.

## What changed

Clojure 1.12.7 disabled function serialization and deserialization by default
(GHSA-x4c4-68gp-vrhc, CLJ-2993). Clojure 1.12.8 replaced that with a read-only
gate:

- Writing a function is always allowed.
- Reading checks `*deserialize-code*`: `true` continues, `false` (the default)
  throws `java.io.NotSerializableException`, and `:unknown` throws
  `RuntimeException`.
- The var is initialized from the `clojure.deserialize.code` system property,
  whose values are `true`, `false`, and `unknown`.
- The 1.12.7 `clojure.serializable.fns` property is removed; setting it does
  nothing.

Plain data — vectors, maps, sets, keywords, and records — is unaffected in both
directions. The risk is code: a function class can be used as a gadget that runs
arbitrary code during deserialization, so a function from an untrusted stream is
an exploit.

```clojure
(import '(java.io ByteArrayOutputStream ByteArrayInputStream
                 ObjectOutputStream ObjectInputStream))

(defn round-trip [x]
  (let [bytes (ByteArrayOutputStream.)]
    (with-open [out (ObjectOutputStream. bytes)]
      (.writeObject out x))
    (with-open [in (ObjectInputStream.
                     (ByteArrayInputStream. (.toByteArray bytes)))]
      (.readObject in))))

(round-trip :ok)
;; :ok

(round-trip inc)
;; 1.12.8 default: java.io.NotSerializableException
```

On 1.12.7 the last form throws on write as well. Do not assume either direction
stays open across the patch line.

## Migrating from 1.12.7

`-Dclojure.serializable.fns=true` is ignored on 1.12.8. A service that set it
to keep a function round trip working now fails on the read side with
`NotSerializableException`. Replace the global property with a scoped read:

- keep the write path as is; it is open again;
- bind `*deserialize-code*` to true around the trusted read, or set
  `clojure.deserialize.code=true` for a JVM that only reads trusted data;
- keep a test that the default still fails for an untrusted stream.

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
3. If a trusted stream must carry code, bind `*deserialize-code*` to true for
   that read, or set `clojure.deserialize.code=true` only in a JVM that reads
   trusted data. A global true accepts code from every stream in the process.

```clojure
(binding [*deserialize-code* true]
  (round-trip trusted-fn))
```

Bindings are per thread: a read on a thread that did not inherit the binding
needs its own. A thread pool task may start without one.

The `unknown` value is a diagnostic:

```bash
-Dclojure.deserialize.code=unknown
```

Every read without an explicit binding then throws `RuntimeException` with
`Code deserialization not allowed - *deserialize-code* bound to :unknown`, so
the stack trace names each path that needs a considered decision. Run it in
staging, replace the property with explicit bindings, then drop it.

## Verify

Check the default and the property before touching an application:

```bash
clojure -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.12.8"}}}' \
  -M -e '(println *deserialize-code*)'
;; false

clojure -J-Dclojure.deserialize.code=unknown \
  -Sdeps '{:deps {org.clojure/clojure {:mvn/version "1.12.8"}}}' \
  -M -e '(println *deserialize-code*)'
;; :unknown
```

Done when the application's own round-trip path is tested with the default
settings (it fails closed) and with the one trusted binding (it succeeds), not
only with a global property.
