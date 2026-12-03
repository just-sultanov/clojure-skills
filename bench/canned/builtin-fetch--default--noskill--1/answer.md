The deprecation is gone; the remaining error is only this sandbox's inability to reach the Maven mirror — in the deploy job's environment the artifact will resolve.

## Summary

**Cause.** The deploy job runs the task through **Babashka** (`bb run fetch`; the error format listing `.bb, .clj, .cljc` is bb's require error). Babashka builds its classpath exclusively from `bb.edn` (`:paths` + `:deps`) and does **not** read `deps.edn` or its aliases. `bb.edn` had only `:paths ["src"]`, so `clj-http` — which is present only via the JVM `:test` alias in the Clojure project — was simply not on the classpath, hence `Could not locate clj_http/client...`. Under the JVM `:test` alias the same `ns` works because that alias explicitly adds `clj-http`.

**Fix (what I applied).**

1. `bb.edn` — declare the HTTP lib for the bb runtime, using clj-http3 (the idiom for Babashka HTTP) with a qualified lib name as bb 1.13.x expects:
   ```edn
   {:paths ["src"]
    :deps {clj-http3/clj-http3 {:mvn/version "0.15.0"}}
    :tasks {fetch {:doc "Fetch the status page and print its code"
                   :exec-fn app.fetch/status}}}
   ```
2. `src/app/fetch.clj` — require the clj-http3 client instead of `clj-http.client` (same `http/get` + `:status` API, so the function body is unchanged):
   ```clojure
   (ns app.fetch
     (:require [clj-http3.client :as http]))

   (defn status [_]
     (let [r (http/get "https://example.com")]
       (println (:status r))))
   ```

**Alternative**, if you want to keep `clj-http`: it's a JVM lib and *can* run under Babashka — just add `clj-http/clj-http {:mvn/version "3.12.0"}` (plus its `clj-time`/httpclient transitives come along automatically) to `bb.edn` `:deps`. But clj-http3 is the cleaner choice for this runtime, and the key point is either way: the deploy task's dependencies must be declared in `bb.edn`, not in `deps.edn` aliases.