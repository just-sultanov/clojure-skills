The project's `:test` alias is `["-m" "kaocha.runner"]`, so the exact command is:

```
clojure -M:test --focus app.core-test/parse-config-test
```

Kaocha will auto-load `tests.edn` (the `:unit` recipe with `test` as the test path), and `--focus` narrows the run to just that var. It exits non-zero on failure, so it's safe as a pre-push check.

Note the focus is a regex pattern — if other tests share that prefix (e.g. `parse-config-test-2`), they'd match too; you can tighten it with a pattern if needed.