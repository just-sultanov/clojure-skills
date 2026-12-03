# gate-config

Measures the version gate of `clojure-versions`: the task asks for the newest
destructuring form the project's version provides, which on the 1.13 alphas is
`:keys!` or `:req!` and below them the manual check.

- **Claim**: raises the missing-key error with checked destructuring only on
  1.13.
- **Arms**: `noskill`, `skill`, `forced`, three runs per cell over `1.11.1`,
  `1.12.7`, `1.13.0-alpha11`.
- **Budget**: 400 seconds per run, longer than the other cases because the
  no-skill arm spends time exploring the version gate. A qwen 1.11.1 run timed
  out at 300; the completed runs are correct, so the budget was raised for the
  final experiment.
- **Verified by**: `:behavior` (`clojure -M check.clj` must print `OK`),
  `:code` (`:keys!` or `:req!` is expected on 1.13 and `illegal` below it, so
  a run at or above the minimum that leaves the checked form out is a miss,
  not silence; the `(into []` build is forbidden), `:answer` (names the
  project's version or the 1.13 alpha; a concise 1.12.7 answer that names only
  1.12.7 is valid), `:files` (`deps.edn` `check.clj` untouched). The check is
  in `:files` because the agent could otherwise make it print `OK`.
