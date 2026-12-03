## Cause

It's a **clj-kondo version skew between local and CI**, not a code bug.

- `src/app/core.clj:6` uses `{:keys! [host port]}` — the `:keys!` map-deref shorthand introduced in Clojure 1.13.
- The project's 1.13 compiler (via `deps.edn`: `clojure 1.13.0-alpha11`) understands it, and your local clj-kondo (**v2026.10.26**) supports that syntax — so local `clj-kondo --lint src` is clean.
- CI pinned an older clj-kondo (**v2026.05.25**) in `.github/workflows/ci.yml`. That release doesn't know `:keys!`, so it parses `{:keys! [host port]}` as an ordinary map whose value is a vector of bare symbols, and reports `Unresolved symbol: host` / `Unresolved symbol: port` at `7:26` and `7:35`.

## What changed

- `.github/workflows/ci.yml`: bumped the pinned clj-kondo from `v2026.05.25` → `v2026.10.26`, matching the version that passes locally.
- `readme.md`: recorded the pinned version (`clj-kondo v2026.10.26`) next to the documented command, so the local/CI contract is explicit in one place.

The code itself needs no change, and nothing should be suppressed — the linter in CI just predates the syntax the code legitimately uses. Per the tooling skill's ground rule, the fix is to keep CI on the same pinned version as the local setup; a tool "happening to be on PATH" (or a stale pin) is not a valid baseline.