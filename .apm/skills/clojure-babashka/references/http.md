# HTTP

Requests with the built-in `babashka.http-client`: methods, options, status
handling, streaming, redirects, and timeouts. JSON and YAML bodies are in
[data.md](data.md); the legacy `curl` wrapper is in [builtins.md](builtins.md).

## Ground rules

- **Use the built-in client.** `babashka.http-client` has been in the binary
  since 1.1.171 and is the default. Do not add `clj-http` or shell out to
  `curl` unless the job needs something it does not expose.
- **A status is not an exception unless you make it one.** The client throws
  on every status outside its success set by default; set `:throw false` when
  the caller inspects `:status`.
- **Close a stream.** `:as :stream` returns the response body as an
  `InputStream`; use `with-open` or copy it immediately.
- **Set a timeout.** A script without one can hang forever on a dead host.
- **Do not retry blindly.** A retry needs an idempotent request and a bounded
  backoff; the client does not add one for you.

## Requests

```clojure
(require '[babashka.http-client :as http]
         '[cheshire.core :as json])

(http/get "https://example.com/api/users")
;;=> {:status 200 :body "…" :headers {...} :request {...}}

(-> (http/post "https://example.com/api/users"
      {:headers {"content-type" "application/json"}
       :body (json/generate-string {:name "Ada"})})
    :body
    (json/parse-string true))
```

| Function       | Method                             |
| -------------- | ---------------------------------- |
| `http/get`     | GET                                |
| `http/post`    | POST                               |
| `http/put`     | PUT                                |
| `http/patch`   | PATCH                              |
| `http/delete`  | DELETE                             |
| `http/head`    | HEAD                               |
| `http/request` | any method with a full options map |

## Options

| Option          | Effect                                                      |
| --------------- | ----------------------------------------------------------- |
| `:headers`      | map of header names to values                               |
| `:query-params` | map appended to the URI                                     |
| `:form-params`  | form-encoded body                                           |
| `:body`         | string, file, or input stream                               |
| `:basic-auth`   | `[user password]` or `{:user ... :pass ...}`                |
| `:oauth-token`  | bearer token                                                |
| `:timeout`      | request timeout in milliseconds                             |
| `:throw`        | `false` to return an exceptional status instead of throwing |
| `:as`           | `:stream` for an `InputStream`, `:bytes` for a byte array   |
| `:async`        | return a `CompletableFuture` of the response                |

- `:query-params` encodes the map; do not paste a query string into the URI.
- `:as :stream` is the way to download a large file or read a binary body.
- `:async` plus `:async-then`/`:async-catch` avoids blocking; prefer the
  synchronous call unless the script does other work while waiting.

## Status and errors

```clojure
(let [{:keys [status body]} (http/get url {:throw false})]
  (if (= 200 status)
    (json/parse-string body true)
    (throw (ex-info "unexpected response" {:status status :body body}))))
```

- The default exceptional set is everything outside
  `200 201 202 203 204 205 206 207 300 301 302 303 304 307`.
- A thrown response is an `ExceptionInfo`; the message names the status.
- The response map always has `:status` and `:body`; `:headers` and `:request`
  are there too.
- Do not treat a 3xx as success when the redirect target matters; inspect the
  final `:request` or disable redirects.

## Redirects

The default client follows redirects. Build a client to change that:

```clojure
(:status (http/get url {:client (http/client {:follow-redirects :never})}))
(:status (http/get url {:client (http/client {:follow-redirects :always})}))
```

- Pass the same client to several requests instead of rebuilding it per call.
- A redirect can turn a POST into a GET at the target; do not rely on the
  method surviving a 301/302.

## Streaming and downloads

```clojure
(require '[clojure.java.io :as io])

(with-open [in (:body (http/get image-url {:as :stream}))]
  (io/copy in (io/file "image.png")))

(let [bytes (:body (http/get small-url {:as :bytes}))]
  (alength bytes))
```

- `:as :stream` is lazy; the connection stays open until the stream is closed.
- `:as :bytes` buffers the whole body; use it only for a known small payload.
- A timeout applies to the request, not to how long a caller reads the stream.

## Testing and custom transports

- `:client` accepts a client record or a Clojure function. A function receives
  the request map and returns the response, which makes a network-free test
  possible:

  ```clojure
  (http/get "https://example.test"
    {:client (fn [_req] {:status 200 :body "ok" :headers {}})})
  ```

- A test should assert the request the code builds, not just the parsed body.
- The client does not retry, cache, or authenticate beyond `:basic-auth` and
  `:oauth-token`; add those deliberately and keep them visible in the caller.
