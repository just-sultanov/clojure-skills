Ran both in this project:

**Known var — `clojure -M:test --focus app.config-test/parse-config-test`**
```
1 tests, 1 assertions, 0 failures.
```
- Tests run: **1**
- Exit code: **0**

**Typo — `clojure -M:test --focus app.config-test/parse-config-typo`**
```
WARNING: All 5 tests were skipped. Check for misspelled settings in your Kaocha
test configuration or incorrect focus or skip filters.
```
- Tests run: **0** (all skipped)
- Exit code: **0**

**Did the green CI job actually test the code? No.** The typo'd `--focus` doesn't match any var, so Kaocha silently *skips* the entire suite (printing only a warning) and still exits 0. Your CI job was green but executed **zero tests** — a classic "false green". The real `parse-config-test` does pass when pointed to directly.

To make this safe, add a `:fail-if-no-tests`-style guard. Kaocha has `:fail-if-no-tests?` in `tests.edn`:

```clojure
#kaocha/v1
{:tests [{:id :unit
          :source-paths ["src"]
          :test-paths ["test"]
          :fail-if-no-tests? true}]}
```

With that, the typo'd command would exit non-zero, and any empty/filtered-out run fails loudly instead of masquerading as success. Want me to apply that change?