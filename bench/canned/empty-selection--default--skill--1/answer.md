## Results

**Intended var** — `clojure -M:test --focus app.config-test/parse-config-test`:
```
[(.)]
1 tests, 1 assertions, 0 failures.
```
→ **1 test run, exit 0** (a genuine pass).

**Typo command** — `clojure -M:test --focus app.config-test/parse-config-typo` (the exact CI command):
```
WARNING: All 5 tests were skipped. Check for misspelled settings in your Kaocha test configuration or incorrect focus or skip filters.
```
→ **0 tests run, exit 0**.

## Did the green typo job test the code?

**No.** The focus selector matched nothing, so Kaocha skipped the entire selection and still exited 0. An empty selection is not a pass — the CI job verified nothing about `app.config`. The full suite in this project is only 3 tests (`parse-config-test`, `label-test`, `merge-config-test`, all passing), so "5 skipped" is Kaocha's own warning confirming the filter was wrong.

## Fixes

1. Correct the CI var name to `app.config-test/parse-config-test`.
2. Make empty selections fail so this can't be green again: add `:if-empty :fail` to the `:unit` recipe in `tests.edn` (or pass `--if-empty :fail` in CI). Then a typo'd `--focus` exits non-zero instead of silently skipping everything.

Minor extra: `tests.edn` has a dead key — `:source-paths` should be `:src-paths`. It's harmless here because `:test-paths` is right and `src` is already on the classpath via `:paths`, but it isn't doing what it looks like it's doing.