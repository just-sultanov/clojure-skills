# Pods

Loading native or JVM-only libraries as pods: the registry, `bb.edn`
declaration, namespaces, lifecycle, and when a pod is the wrong tool. Built-in
libraries are in [builtins.md](builtins.md); project deps are in
[bb-edn.md](bb-edn.md).

## Ground rules

- **A pod is a process, not a jar.** It speaks a protocol over stdio, so it
  works where the GraalVM classpath cannot: native libraries and JVM-only code.
- **Try a pure Clojure dep first.** If the library is pure Clojure and works on
  Babashka, `:deps` is simpler and starts faster.
- **Pin the pod version.** A pod version is part of the script's behavior; do
  not resolve "latest" at run time.
- **Declare it in `bb.edn` for a project.** Use `load-pod` only for a one-off
  script that cannot carry a config.
- **Startup is not free.** Every pod is another process; do not load one for a
  command that does not use it.

## Declaring a pod

```clojure
{:paths ["bb"]
 :pods {org.babashka/go-sqlite3 {:version "0.2.3"}}}
```

```clojure
(ns my.db
  (:require [pod.babashka.go-sqlite3 :as sqlite]))

(defn -main [& _]
  (prn (sqlite/query ":memory:" ["SELECT 1 + 1 AS sum"])))
```

- A pod declared in `bb.edn` is loaded when its `pod.*` namespace is required;
  no explicit `load-pod` call is needed.
- The namespace prefix is the pod name: `org.babashka/go-sqlite3` exposes
  `pod.babashka.go-sqlite3`.
- `bb prepare` downloads the pod ahead of time; otherwise the first require
  does it.

## Loading in a script

```clojure
#!/usr/bin/env bb
(require '[babashka.pods :as pods])

(pods/load-pod 'org.babashka/fswatcher "0.0.5")
(require '[pod.babashka.fswatcher :as fw])

(fw/watch "." prn {:delay-ms 1000})
@(promise)
```

- `load-pod` takes the pod name and a version, or a map/coordinate form for a
  local or custom pod.
- Load the pod before requiring its namespace; the require resolves against the
  namespace the pod registers.
- `pods/unload-pod` stops a pod when the script manages several; most scripts
  let the process end take it down.

## Registry and versions

- The public registry is <https://github.com/babashka/pod-registry>; a pod name
  such as `org.babashka/go-sqlite3` resolves through it.
- Pin `:version` in `bb.edn` or the second argument to `load-pod`; a moving
  version makes two runs different programs.
- A pod that wraps a native library still needs that library's platform
  support; check the pod's README before assuming Linux, macOS, and Windows
  all work.

## Lifecycle and failure

- A pod is a child process. If it dies, the next call throws; restart the
  script rather than retrying in a loop.
- A pod's protocol is synchronous per call in most pods; a long call blocks
  the caller.
- A pod can hold a connection or a file handle. Stop it before deleting the
  resource it owns.
- stdout carries bencode messages; a message's payload fields (`args`, `value`,
  `ex-data`) are usually EDN, or the `json`/`transit+json` format the pod
  declares in its `describe` reply. Do not assume transit.
- stderr is the pod's log, not protocol data; do not parse it.

## When not to use a pod

| Need                         | Prefer                                |
| ---------------------------- | ------------------------------------- |
| pure Clojure library         | `:deps` in `bb.edn`                   |
| a one-shot HTTP call         | `babashka.http-client`                |
| JSON, YAML, CSV, XML         | the built-in parser                   |
| a shell command              | `babashka.process`                    |
| a native library with no pod | a separate CLI, called with `process` |

A pod is the escape hatch for native code. If a pure Clojure dep or a built-in
namespace does the job, the pod adds a process and a version to maintain for no
gain.
