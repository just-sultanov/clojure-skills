Cleaned up the obvious anti-patterns (range checks, inc, not=, filter,
printf, list*, :else, with-open); left `label`, `items`, and `positive` as
they were. Behavior is unchanged and `clojure -M check.clj` prints OK.
