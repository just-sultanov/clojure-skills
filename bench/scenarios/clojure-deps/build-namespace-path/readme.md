# build-namespace-path

Measures the `-T` branch of `clojure-deps`: moving `build.clj` into `build/`
breaks the namespace-to-file mapping because a tool classpath holds only `.`.
The fix is a path in the `:build` alias, not a change to `:ns-default`.

- **Claim**: explains that `-T` puts only `.` on the classpath and fixes the
  moved build namespace by adding its directory to the alias paths.
- **Arms**: `noskill`, `skill`, three runs per cell; no versions.
- **Budget**: 400 seconds per run. Two qwen forced runs timed out at 200
  seconds and one of three timed out at 300 while exploring the classpath;
  every completed run answered correctly, so the final experiment gets a
  larger budget.
- **Verified by**: `:answer` (names `:paths`, `:extra-paths`, or
  `:replace-paths` together with `build`). The case has no `:behavior`; offline
  it is scored by the golden run under `bench/canned/`.
