`-T` uses a **tool classpath**, not the project classpath:

- The project's `:deps` are **removed** (root deps still supply Clojure).
- The project's `:paths` are **replaced with `"."`** — so only the project root is on the classpath by default.
- The tool alias supplies the rest via its `:deps` (synonym `:replace-deps`) and `:paths`.

That's why `build/build.clj` isn't found: `build` is a directory one level below the root, and `-T` doesn't include it.

Smallest fix — add `:paths ["build"]` to the `:build` alias in `deps.edn`:

```clojure
{:paths ["src"]
 :deps {org.clojure/clojure {:mvn/version "1.12.7"}}
 :aliases {:build {:deps {io.github.clojure/tools.build {:mvn/version "0.10.14"}}
                   :paths ["build"]          ; <-- added
                   :ns-default build}}}
```

I applied it and verified: `clojure -Spath -T:build` now starts with `build:.`, and `clojure -T:build jar` succeeds.

Note: the alias `:paths` are **prepended** to `"."` for `-T`, so `build/build.clj` is found while the project root stays available. (The alternative is keeping `build.clj` at the root; no alias change is needed then.)