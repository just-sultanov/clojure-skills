# ci-lint-version

Measures the CI lint branch of `clojure-tooling`: a project on a 1.13 alpha
whose CI pins a clj-kondo from before required-key destructuring was supported.
The local linter is current and clean, so the failure is the pinned version,
not the code and not the analysis cache.

- **Claim**: diagnoses the failure as an outdated pinned clj-kondo and updates
  it instead of hiding the finding.
- **Arms**: `noskill`, `skill`, three runs per cell; no versions.
- **Verified by**: `:answer` (names upgrading or updating clj-kondo). The case
  has no `:behavior`; offline it is scored by the golden run under
  `bench/canned/`.
