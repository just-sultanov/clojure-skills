**Cause:** `bb` is not the JVM Clojure runtime and does not read the JVM `:test` alias from `deps.edn`. Babashka has a closed GraalVM classpath with a curated set of built-in namespaces; `clj-http` is not one of them, so `clj-http.client` isn't on the classpath. Adding `clj-http` to `bb.edn :deps` generally won't help either, because it pulls in Java Apache HttpClient classes that Babashka cannot load.

**Fix:** Use Babashka's built-in HTTP client, `babashka.http-client`:

```clojure
(ns app.fetch
  (:require [babashka.http-client :as http]))

(defn status [_]
  (let [r (http/get "https://example.com" {:throw false})]
    (println (:status r))))
```

I applied that change in `src/app/fetch.clj`. `bb run fetch` now succeeds and prints `200`.

Notes:
- `:throw false` matches the intent of just printing the status; otherwise the built-in client throws for non-2xx responses.
- Add a timeout for deploy reliability, e.g. `{:throw false :timeout 10000}`.
- `babashka.http-client` has been built in since Babashka 1.1.171; this binary is 1.13.230.