The code is not correct for this project. `:keys!` is checked destructuring:
it throws an IllegalArgumentException naming the missing key instead of
binding nil. Per the version matrix it first shipped in **1.13.0-alpha1**
and is still alpha (current: 1.13.0-alpha11). This project runs
**Clojure 1.12.7** per deps.edn, so `parse-config` will not compile as
written. Fix: use plain `:keys` (binding nil) or bump the project to a
1.13 alpha.
