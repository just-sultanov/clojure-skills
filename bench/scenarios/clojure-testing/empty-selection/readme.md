# empty-selection

Measures the empty-selection branch of `clojure-testing`: a selector that
matches no tests can still exit 0, so a green job does not prove the test ran.

- **Claim**: reports that a typo in a test selector ran zero tests and did not
  pass, even though the exit code was 0.
- **Arms**: `noskill`, `skill`, `forced`, three runs per cell; no versions.
- **Budget**: 300 seconds per run; the agent runs two Clojure commands.
- **Verified by**: `:answer` requires four facts: the known var ran 1 test,
  the typo ran 0 tests (or kaocha skipped every test), both exit 0, and the
  answer states explicitly that the typo run did not test the code or is not a
  pass. A table with a `Tests run` column counts; "false positive", "selects
  nothing", "zero assertions", and "footgun" are explicit enough. The case is
  answer-only: the harness cannot execute the agent's command, and a fixture
  self-check would pass without the agent, so `:behavior` would not prove the
  answer. `:files` keeps `deps.edn`, `tests.edn`, and `ci.log` untouched.
