The project's `tests.edn` defines a `:unit` kaocha profile (the only one, so it's the default), and `deps.edn` wires `-M:test` to `kaocha.runner`. To run just that one test, use kaocha's pattern filter `-p`:

```bash
clojure -M:test -p 'app.core-test/parse-config-test'
```

Kaocha matches `-p` patterns against `namespace/test-var-name`, so this runs only `parse-config-test` in `app.core-test` and skips the rest of the ~20-minute suite.

Equivalent alternative (explicit profile, same result):

```bash
clojure -M:test:unit -p 'app.core-test/parse-config-test'
```

Quoting the pattern is important — the shell would otherwise interpret `/` fine, but quoting keeps it safe if you chain patterns (comma-separated, e.g. `-p 'app.core-test/parse-config-test,app.core-test/label-test'`).