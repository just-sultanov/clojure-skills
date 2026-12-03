# reload-running-process

Measures the reload branch of `clojure-repl`: an edited source file is not
reloaded in the running session, so the process keeps the old var. A fresh JVM
would read the file, which rules out a broken edit.

- **Claim**: picks up the edited file with `require :reload`, and names a
  protocol or record change as the restart case.
- **Arms**: `noskill`, `skill`, three runs per cell; no versions.
- **Verified by**: `:answer` (names `:reload`/`:reload-all` or
  `alter-var-root`). The case has no `:behavior`; offline it is scored by the
  golden run under `bench/canned/`.
