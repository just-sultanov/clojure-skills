# Addressing

How `--at`, `--line`, `--var`, and `--in` resolve to exactly one form. How
to build a call is in [commands.md](commands.md); what a run prints and how
to recover is in [results.md](results.md).

## `--at`

Parse the value as exactly one form; zero or several is usage. The matcher is
tree equality: the argument must parse to the same tree as the target, so
whitespace and line breaks never matter and `(f x)` matches a form written
across several lines. Commas and comments are never significant; `#_` is
skipped unless `--include-uneval`.

| tag               | written as                                   | comparison                         | notes                                             |
| ----------------- | -------------------------------------------- | ---------------------------------- | ------------------------------------------------- |
| token             | `foo`, `:k`, `1`, `"s"`, `nil`               | text equal                         | `1`, `01`, `1N`, `1.0` differ                     |
| regex             | `#"re"`                                      | text equal                         |                                                   |
| list, vector, set | `(…)`, `[…]`, `#{…}`                         | same tag, children in source order | sets are ordered, not multisets                   |
| map               | `{…}`                                        | same tag, children in source order | `{:a 1 :b 2}` ≠ `{:b 2 :a 1}`                     |
| namespaced map    | `#:a{…}`, `#::{…}`                           | qualifier text plus the inner map  | `#:a{:b 1}` ≠ `{:a/b 1}`                          |
| meta              | `^:private foo`                              | metadata and target                | the wrapper and its target are candidates         |
| quote family      | `'x`, `` `x ``, `~x`, `~@x`, `@x`, `#'x`     | wrapper plus child                 | `'x` is not `(quote x)`                           |
| reader macro      | `#js {}`, `#inst "…"`, `#t/x 1`, `#?`, `#?@` | tag plus children as written       | `#t/x` alone does not parse                       |
| fn                | `#(…)`                                       | as written; `%`, `%1` are tokens   | copy the whole `#(…)`; the body has no inner list |
| eval              | `#=(…)`                                      | wrapper plus child                 | never evaluated                                   |
| uneval            | `#_x`                                        | skipped by default                 | with the flag, its child is addressable           |

Zero matches is exit 2; when the text is a decimal integer and that line starts
a form, the message adds `; hint: did you mean --line N?`. Two or more matches
is exit 2 and lists every `file:row:col <preview>`; the tool never takes the
first.

## `--line`

1-based. Candidates are forms starting on that line; comments and whitespace
are not candidates. Wrapper forms are candidates too: a quote, syntax-quote,
unquote, unquote-splicing, deref, var, eval, or meta wrapper starting on the
line wins over its target, because it is the shallower form. The shallowest
depth wins; a tie is exit 2 with both columns. No form on the line is exit 2,
with a `--include-uneval` hint when the only forms there are inside `#_`.

## `--var`

Matches top-level forms whose head is one of `def`, `defn`, `defn-`,
`defmacro`, `defmulti`, `defonce`, `defprotocol`, `deftype`, `defrecord`,
`definterface`, `definline`, `deftest`, plus `ns`. The name is the second
significant child, and `:meta` is unwrapped on the form and on the name. An
`ns` form is the exception: its name is the literal `ns`, so address it with
`--var ns`, never with the namespace symbol. Duplicate names are exit 2 with a
hint naming the recovery: `--feature` when the copies sit in different
reader-conditional branches, `--line <row>` when they start on different rows,
and `--at` otherwise. `defmethod` is not a var and `defspec` is not in the
recognised set; address both with `--at`.

A `defn` inside `(do …)`, `(comment …)`, or any other form is not a var. A
top-level `#?` branch is a top-level scope, so in `.cljc` the same name in two
branches is ambiguous with both locations. Pass `--feature :clj` (or another
keyword) to select one branch; `:default` is the fallback when no branch
matches.

## `--in`

Each level is a name or an address. A name starts with a letter or one of
`_ * + ! - < > = ? $ % & .` and resolves like `--var`; anything else — a
digit, a quote, a bracket — parses as one address and matches like `--at`.
The first level searches the file; each later level searches the descendants
of the previous match, excluding it. Every level must match once: zero is
exit 2 and says when the form exists outside the scope; several list the
matches.

With `--include-uneval` a name also matches a var inside a `#_` in a top-level
scope: a top-level `#_`, or a `#_` inside a top-level `#?` branch. This is the
one way a name differs from `--var`, which ignores the flag. A name that
matches only inside `#_` is exit 2 with the flag hint, and a root-level name
without a narrower scope is exit 2 with an `--at` hint.

Start wide only when the scope is genuinely ambiguous: `--in process --at
'[x 1]'` fails when `process` holds two identical binding vectors; add
`--in '(let [x 1] (g x y))'` and the second level picks one. When a level
lists several matches, read the list and narrow the address; never edit the
file to break a tie.
