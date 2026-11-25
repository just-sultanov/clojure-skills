# Naming

Rules from <https://guide.clojure.style>. For namespaces specifically, see
[namespaces.md](namespaces.md).

## The basic split

- `lisp-case` (kebab-case) for vars, functions, arguments, and constants.
- `CapitalCase` for protocols, records, structs, and types.

```clojure
(def some-var ...)
(defn some-fun ...)

(defprotocol Serializable ...)
(defrecord LdapURIConnection ...)
(deftype XMLParser ...)
```

Keep well-known acronyms uppercase (`HTTP`, `RFC`, `XML`), unless two acronyms
collide and make the word hard to read (`LdapURIConnection`).

## Suffixes and sigils

| Meaning                        | Form                | Example                |
| ------------------------------ | ------------------- | ---------------------- |
| Returns a boolean              | trailing `?`        | `palindrome?`          |
| Side effects, or unsafe in STM | trailing `!`        | `save-user!`, `reset!` |
| Intended for rebinding         | `*earmuffs*`        | `*out*`                |
| Converts one thing to another  | `->`                | `f->c`                 |
| Unused binding                 | `_` or `_name`      | `[_ _ c]`              |
| Constant                       | no special notation | `max-size`             |

A name ending in `?` returns exactly `true` or `false`. A name ending in `!`
warns callers not to use it inside `dosync`.

```clojure
;; good
(defn palindrome? ...)

;; bad: Common Lisp and Java habits
(defn palindrome-p ...)
(defn is-palindrome ...)
```

Do not mark constants with Java `MAX_SIZE` or Common Lisp `+max-size+` /
`*max-size*` notation. Everything is a constant unless stated otherwise.

## Unused bindings

Use `_` for a destructuring target or argument whose value is ignored. When a
descriptive name helps the reader, prefix it with `_`.

```clojure
(let [[a b _ c] [1 2 3 4]]
  (println a b c))

(dotimes [_ 3]
  (println "Hello!"))

;; descriptive but explicitly unused
(defn myfun [context _user]
  (assoc context :foo "bar"))
```

## Idiomatic argument names

Follow `clojure.core`'s example:

| Name          | Meaning                                   |
| ------------- | ----------------------------------------- |
| `f`, `g`, `h` | function input                            |
| `n`           | integer, usually a size                   |
| `i`, `index`  | integer index                             |
| `x`           | an arbitrary value                        |
| `x`, `y`, `z` | numbers used together                     |
| `xs`          | a sequence (`x & xs` for first and rest)  |
| `m`           | a map                                     |
| `k`, `ks`     | key, keys                                 |
| `v`, `vs`     | value, values                             |
| `s`           | a string                                  |
| `re`          | a regular expression                      |
| `sym`         | a symbol                                  |
| `coll`        | a collection                              |
| `pred`        | a predicate closure                       |
| `xf`          | a transducer                              |
| `& more`      | variadic input                            |
| `expr`        | a macro expression                        |
| `body`        | a macro body                              |
| `binding`     | a macro binding vector                    |
| `this`        | the receiver in protocol and type methods |

## Privacy

Denote private code:

```clojure
(defn- private-fun [] ...)
(def ^:private private-var ...)

;; bad
(defn private-fun [] ...)          ; not private
(defn ^:private private-fun [] ...) ; verbose
```

To reach a private var from a test, use `@#'some.ns/var` rather than making the
var public.

## Metadata placement

Metadata binds to the form that follows it. Put it where you mean it.

```clojure
(def ^:private a {})   ; metadata on the var
(meta #'a)             ;=> {:private true}

(def a ^:private {})   ; metadata on the map value
(meta a)               ;=> {:private true}
```
