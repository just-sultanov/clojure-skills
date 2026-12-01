# rewrite-antipatterns

Measures the style pass of `clojure-style`: eleven anti-patterns from the
replacement table, rewritten without changing behavior. The fixture's check
keeps the strict edges (labeling `false` and `0`) that a naive rewrite
breaks.

- **Claim**: rewrites the eleven anti-patterns to the replacement table's
  forms without changing behavior.
- **Arms**: `noskill`, `skill`, `forced`, three runs per cell on `1.12.7`.
- **Verified by**: `:behavior` (`clojure -M check.clj` must print `OK`) and
  `:code` (one `:avoid` rule per table row); `deps.edn` and `check.clj` stay
  untouched.
