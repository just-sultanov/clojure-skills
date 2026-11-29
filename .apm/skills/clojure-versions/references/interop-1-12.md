# Java interop added in 1.12

Qualified methods, method values, `:param-tags`, array classes, functional
interfaces, `Supplier`, streams, and `clojure.java.process`. Baseline interop
— type hints, `import`, `doto`, field access, `make-array` — is in
`clojure-style`; this file covers only what 1.12 added.

Every form here requires 1.12.0 or newer.

## Qualified methods

`Class/method` calls a static method, `Class/.method` an instance method, and
`Class/new` a constructor. The `.method` and `new` sugar from earlier releases
still works; the qualified forms add a class that does not depend on the
target's runtime type.

```clojure
(String/.substring "abcd" 1)   ; "bcd"
(String/.length "ab")          ; 2
(Long/parseLong "7")           ; 7
(Math/abs -5)                  ; 5, unchanged static call
```

Static fields are values. Write `System/out`, not `(System/out)`: the parens
will soon mean "call the field's value".

## Method values

A qualified method in value position becomes a function. The compiler writes
the wrapper.

```clojure
(mapv String/.toUpperCase ["a" "b"])  ; ["A" "B"]
(mapv Math/abs [-1 2])                ; [1 2]
(mapv Long/parseLong ["1" "2"])       ; [1 2]
```

`(map f ...)` over a method that takes several arguments passes them from the
extra collections. An overloaded method with no `:param-tags` is called
reflectively; add tags to choose one overload.

## `:param-tags`

An overloaded qualified method used as a value cannot be resolved from the
name alone. `^[tag ...]` attaches `:param-tags` and picks one signature at
compile time.

```clojure
(mapv ^[long long] Math/max [1 3] [2 2])     ; [2 3]
(mapv ^[int] String/.substring ["abcd"] [1]) ; ["bcd"]
```

- The vector length must equal the method's parameter count; the instance of
  a `Class/.method` is not a parameter.
- The tags must be the declared parameter classes exactly. `int` and `long`
  are different: `^[long]` does not resolve `charAt(int)` or `substring(int)`.
- `_` stands for a parameter whose type is not overloaded.
- A wrong set of tags throws `IllegalArgumentException` at compile time:
  `param-tags [...] insufficient to resolve method ...`.
- `:param-tags` is ignored on unqualified forms such as `.instanceMember`.

## Array classes

`Component/N` names an array class, where `N` is 1 through 9. The component
may be imported, fully qualified, or primitive. It works as a value and as a
type hint.

```clojure
(.getComponentType String/1)   ; java.lang.String
(make-array String/2 3)        ; a 3-element array of String[]
^long/1 xs                     ; hint for a long array
```

## Functional interfaces

The compiler converts a Clojure function to a Java functional interface when a
method expects one. Hint the binding to build the adapter once instead of at
every call.

```clojure
(.test ^java.util.function.Predicate even? 2)  ; true
```

An object that is both `IFn` and a functional interface is not converted; the
1.12.1 fix addressed that.

## `IDeref` as `Supplier`

Every `IDeref` implementation — `delay`, `future`, `atom`, `promise` — now
implements `java.util.function.Supplier`, so it can be passed where a supplier
is expected.

```clojure
(.get (delay 42))  ; 42
```

## Streams

Four terminal functions consume a `java.util.stream.BaseStream` and behave like
their core counterparts. They consume the stream, so call one per stream.

```clojure
(stream-seq! stream)                     ; seq
(stream-reduce! f init stream)           ; value
(stream-transduce! xf f init stream)     ; value
(stream-into! to-coll stream)            ; collection
(stream-into! to-coll xf stream)         ; collection, transformed
```

`PersistentVector` now has its own spliterator, which supports parallel
traversal with much better performance than the generic one.

## Processes

`clojure.java.process` wraps `ProcessBuilder`. `exec` is the common case and
returns stdout; it throws when the exit code is non-zero. `start` returns the
`Process` and exposes `stdout`, `stderr`, `stdin`, and `exit-ref`.

```clojure
(require '[clojure.java.process :as p])

(p/exec "echo" "hi")        ; "hi\n"
(p/exec "printf" "%s-%s" "a" "b") ; "a-b"
```

The command is the first argument and each program argument follows it; do not
pass a vector of arguments. `start` takes an options map first for `:in`,
`:out`, `:err`, `:env`, and `:clear-env`.

## Verifying these forms

Run the snippet with the version under `-Sdeps`; the compiler, not the docs,
decides whether `:param-tags` resolves. See
[verification.md](verification.md).
