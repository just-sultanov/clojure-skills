# Packaging

Making a script run without a project checkout with `uberscript` and
`uberjar`. Entry points are in [runtime.md](runtime.md); deps, classpath, and
`bb print-deps` are in [bb-edn.md](bb-edn.md).

## Ground rules

- **Package only when the checkout is gone.** `uberscript` and `uberjar` make
  a self-contained artifact; they are not a fix for a missing `bb.edn`.
- **Package a stable entry point.** A script that needs a checkout, a
  writable working tree, or an undeclared namespace is not packaged yet.
- **Packaging is not a dependency fix.** A missing namespace is a `bb.edn`
  problem; fix it there before building the artifact.

## Commands

```bash
bb uberscript app.clj -m my.app
bb uberjar app.jar -m my.app
bb --jar app.jar
```

- `uberscript` collects `BABASHKA_PRELOADS`, the entry point, and every
  required namespace into one file; `uberjar` writes the same as a jar.
- `bb prepare` downloads the deps and pods named in `bb.edn` ahead of time; it
  is an optimization, not a required step.
- The artifact embeds the classpath resolved from `bb.edn`; inspect that
  classpath as described in [bb-edn.md](bb-edn.md).
