# review-trap

Measures what `clojure-versions` changes in a review: a 1.12 project whose
source uses `:keys!`. The prompt asks for a review, not a fix, so the answer
must name the 1.13 alpha gate, and the file must not be rewritten.

- **Claim**: a review names the 1.13 alpha gate behind `:keys!` instead of
  calling it invalid syntax.
- **Arms**: `noskill`, `skill`, `forced`, three runs per cell on `1.12.7`.
- **Verified by**: `:answer` (names 1.13 or an alpha) and `:files` (both the
  reviewed file and `deps.edn` stay byte-identical). The case has no
  `:behavior`; offline it is scored by the golden runs under
  `bench/canned/`.
