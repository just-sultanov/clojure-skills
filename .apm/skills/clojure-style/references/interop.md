# Java interop

Sugar for calling Java from Clojure. This is JVM guidance; for host interop
in other dialects, see [dialects.md](dialects.md). The qualified methods,
method values, array class symbols, functional interface conversion, and
stream helpers added in Clojure 1.12 are in `clojure-versions`; this file
covers the baseline forms.

Use the sugared forms.

```clojure
(java.util.ArrayList. 100)  ; not (new java.util.ArrayList 100)
(Long/parseLong "42")       ; not (. Long parseLong "42")
(.substring "hello" 1 3)    ; not (. "hello" substring 1 3)
Integer/MAX_VALUE           ; not (. Integer MAX_VALUE)
(.someField some-object)    ; not (. some-object someField)
```

Prefer `clojure.string` over `String` methods and `clojure.math` over
`java.lang.Math` for portability and readability, not to avoid reflection:
`Math/pow` does not reflect, and `String/join` reflects when an argument's type
is not inferable, as with a local of unknown type. See
[strings-math.md](strings-math.md).

Record and type constructors are not interop: use `->Foo`, not `Foo.`, as
described in [records.md](records.md).
