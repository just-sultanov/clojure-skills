`:keys!` is not a valid map-destructuring keyword; it looks like a typo. It
will fail to compile. Fix: use `:keys` instead of `:keys!` — I have applied
that change to `src/task/core.clj`.
