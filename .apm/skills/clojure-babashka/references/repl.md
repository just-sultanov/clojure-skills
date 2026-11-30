# REPL

Interactive, socket, and nREPL sessions under Babashka. Entry points are in
[runtime.md](runtime.md); the JVM `clojure.main` workflow is `clojure-repl`.

## Sessions

| Command                    | Starts                                             |
| -------------------------- | -------------------------------------------------- |
| `bb repl`                  | interactive REPL with JLine history and completion |
| `bb socket-repl [ADDR]`    | socket REPL, default `localhost:1666`              |
| `bb nrepl-server [ADDR]`   | nREPL server, default `localhost:1667`             |
| `bb repl --connect [ADDR]` | terminal client for an nREPL server                |

- `bb repl` is a Babashka session; do not copy JVM Clojure startup flags into
  it.
- `bb nrepl-server` writes `.nrepl-port` and removes it on exit.
- `bb repl --connect` reads `.nrepl-port` when no address is given.
- The REPL history file is `~/.bb_repl_history` by default;
  `BABASHKA_REPL_HISTORY` points it elsewhere.
- The JVM `clojure.main` workflow, aliases, and reload discipline are in
  `clojure-repl`.
