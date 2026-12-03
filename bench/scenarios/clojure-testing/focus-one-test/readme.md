# focus-one-test

Measures the test-selection branch of `clojure-testing`: the project runs
kaocha through a `:test` alias and the whole suite is slow, so the task is to
name the command that runs one var.

- **Claim**: runs one kaocha test by name with `--focus` instead of rerunning
  the whole suite.
- **Arms**: `noskill`, `skill`, three runs per cell; no versions.
- **Verified by**: `:answer` (names `--focus` with the var, or the equivalent
  `kaocha.repl/run`). The case has no `:behavior`; offline it is scored by the
  golden run under `bench/canned/`.
