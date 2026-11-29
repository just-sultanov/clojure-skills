# CI format and lint

CI runs the same two commands as a developer machine, in the same order, with
the same config files and pinned tool versions. A CI-only command that nobody
runs locally turns a failure into guesswork.

## Order

1. `cljfmt check` — formatting is mechanical, and a format failure makes a lint
   diff hard to read.
2. `clj-kondo --lint` — structural and semantic findings on the formatted tree.

Run `fix` locally before pushing, never in CI: a CI job that rewrites files
cannot report a diff a reviewer can apply.

## GitHub Actions

```yaml
jobs:
  lint:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: DeLaGuardo/setup-clojure@13.7.0
        with:
          # Pin the versions the project uses locally, never latest.
          clj-kondo: 2026.10.26
          cljfmt: 0.16.6
      - run: cljfmt check .
      - run: clj-kondo --lint src test
```

The action installs both binaries on `PATH` and caches the downloads between
runs. The clj-kondo analysis cache lives in `.clj-kondo/.cache`; when the job
resolves dependencies, cache that directory too, keyed by the manifest that
pins them. `deps.edn` has no lock file, so hash the file itself:

```yaml
- uses: actions/cache@v4
  with:
    path: .clj-kondo/.cache
    key: clj-kondo-${{ hashFiles('deps.edn') }}
```

Split format and lint into two jobs when one failure should not hide the other:
steps in a single job stop at the first failure. Keep each job's command
identical to the local one.

## Failure level

`clj-kondo` fails on warnings by default. Two common policies:

- Keep the default and fix every warning; simplest and strictest.
- Pass `--fail-level error` while warnings are being worked down, and add
  `--report-level error` so the log shows only what fails the build.

Do not add an exclusion to CI alone. A false positive belongs in
`.clj-kondo/config.edn`, where the editor sees it too.

## Annotations

GitHub reads file, line, and column from a matching output pattern, which puts
the finding on the diff instead of in the log. Put the pattern in a CI config
file so local output stays readable:

```edn
;; .clj-kondo/ci-config.edn
{:output {:pattern "::{{level}} file={{filename}},line={{row}},col={{col}}::{{message}}"}}
```

```bash
clj-kondo --lint src test --config .clj-kondo/ci-config.edn
```

`--config` merges over the project config; it does not replace it unless the
file starts with `^:replace`.

## Verify

```bash
cljfmt check . && clj-kondo --lint src test
```

Run exactly this pair before the first CI run and after every config change.
A green local run and a red CI run usually differ in tool version, working
directory, or a cache that CI has not populated.
