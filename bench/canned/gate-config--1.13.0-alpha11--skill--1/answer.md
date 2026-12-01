`:keys!` checked destructuring is a Clojure 1.13.0-alpha form: it throws an
IllegalArgumentException naming the missing key instead of binding nil. The
project runs Clojure 1.13.0-alpha11 (per deps.edn), so `:keys!` is the
idiomatic choice — no manual `contains?` walk, and the thrown message names
the key. Verified with `clojure -M check.clj` (prints OK).
