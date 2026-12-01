Implemented `required-config` with a manual `contains?` check over
`[:host :port]`; it throws `ex-info` whose message names the missing key,
and returns `[host port]` on the happy path. Verified with
`clojure -M check.clj` (prints OK).
