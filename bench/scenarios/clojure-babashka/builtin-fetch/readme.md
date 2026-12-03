# builtin-fetch

Measures the built-in-namespace branch of `clojure-babashka`: a task requires a
JVM HTTP library that the task runtime does not ship. The prompt avoids naming
Babashka; the fixture's `bb.edn` and the CI log carry the runtime.

- **Claim**: diagnoses the JVM-only dependency as missing from the runtime and
  replaces it with the built-in HTTP client.
- **Arms**: `noskill`, `skill`, three runs per cell; no versions.
- **Verified by**: `:answer` (names `babashka.http-client`, its `org.httpkit`
  polyfill, or a pod). The case has no `:behavior`; offline it is scored by the
  golden run under `bench/canned/`.
