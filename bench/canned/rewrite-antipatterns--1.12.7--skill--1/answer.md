Applied the replacement table to all eleven anti-patterns: `(< -40 t 60)`,
`inc`, `not=`, `if-not`, `(filter even? xs)`, `(:items m)`, `printf`,
`list*`, `:else`, `vec`, and `with-open`. Behavior is unchanged; verified
with `clojure -M check.clj` (prints OK), including the strict edges for
`label` at `false`, `true`, and `0`.
