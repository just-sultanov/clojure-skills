# test.check

Property-based tests: `defspec`, generators, shrinking, and reproducing a
seeded failure. A property states an invariant that holds for all inputs and
complements named examples; it replaces none.

## Setup

```clojure
;; deps.edn
:aliases
{:test {:extra-deps {org.clojure/test.check {:mvn/version "1.1.3"}}}}
```

`clojure.test.check` is built into Babashka behind the `:feature/test-check`
gate, but the `clojure.test.check.clojure-test` namespace is not — see
`clojure-babashka` for the built-in shape.

## A property

```clojure
(ns my.app-test
  (:require [clojure.test.check.clojure-test :refer [defspec]]
            [clojure.test.check.generators :as gen]
            [clojure.test.check.properties :as prop]))

(defspec sort-is-idempotent 100
  (prop/for-all [v (gen/vector gen/small-integer)]
    (= (sort v) (sort (sort v)))))
```

- `defspec` defines a `clojure.test` var, so every runner in this skill
  picks it up with no further wiring.
- Write the iteration count — it defaults to 100 when omitted, and an
  explicit number documents the cost of the property.
- State an invariant, not an example with random input: a round trip
  `(= x (decode (encode x)))`, idempotence, order preservation, count
  preservation. If the property restates one input, write an `is`
  example instead.

## Generators

- Try a generator at the REPL before writing the property:
  `(gen/sample gen/small-integer)` and `(gen/generate g)` show what it
  actually produces. Generated size grows with the sample index, so
  failures surface early on small values.
- Scalars: `gen/nat`, `gen/small-integer`, `gen/large-integer`,
  `gen/double`, `gen/boolean`, `gen/uuid` (does not shrink), `gen/char`,
  `gen/string`, `gen/string-alphanumeric`, `gen/keyword`, `gen/symbol`.
- Compound: `(gen/vector g)`, `(gen/list g)`, `(gen/set g)`,
  `(gen/map kg vg)`, `(gen/tuple g1 g2)` for heterogeneous vectors,
  `(gen/hash-map :k g)`.
- Choice and constants: `(gen/elements coll)`, `(gen/one-of [g1 g2])`,
  `(gen/frequency [[2 g1] [1 g2]])`, `(gen/return x)`.
- Shape the value with `fmap`, constrain it with `not-empty` and
  `such-that`, depend on a generated value with `bind`, build trees with
  `recursive-gen`. Prefer `fmap` over a constructor instead of
  post-processing in `for-all`.

```clojure
(def email-gen
  (gen/fmap (fn [[name domain]] (str name "@" domain))
            (gen/tuple (gen/not-empty gen/string-alphanumeric)
                       (gen/elements ["gmail.com" "example.org"]))))
```

- `such-that` retries and can fail to generate; when the filter is
  structural, `fmap` a value that satisfies it by construction.
- `test.chuck` adds string and regex generators when the built-ins do not
  reach.

## Failure: shrink and seed

```clojure
(clojure.test.check/quick-check 100 my-property)
;; => {:result false, :pass? false, :seed 1528580707376,
;;     :fail [[-3]], :shrunk {:smallest [[0]]}, ...}
```

- On failure, test.check shrinks the input automatically. Read `:fail`
  (the first failing input) and `[:shrunk :smallest]` (the minimal case
  that still fails) — debug against the smallest case, not the raw one.
- `:seed` reproduces the exact run: pass it back to `quick-check` while
  hunting, and drop it when committing. A property is deterministic for
  a seed.
- `quick-check` at the REPL explores a property without defining a test;
  `defspec` is the committed form.
- When the smallest case matters, keep it: turn it into a named `is`
  example beside the property so the failure stays readable
  ([failures.md](failures.md)).
