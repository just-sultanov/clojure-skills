# Pairs and parity

Which collections pair their children, which side an anchor must be on, and
the parity scan. Placement of an inserted pair is in [layout.md](layout.md);
payloads in [payloads.md](payloads.md); how to build a call in
[commands.md](commands.md).

Pair collections are a map, a namespaced map's inner map, and the binding
vector of `let`, `loop`, `when-let`, `if-let`, `when-some`, `if-some`,
`with-open`, `binding`, `with-redefs`, and `with-local-vars`. Not pairs: `for`
and `doseq` modifiers, `letfn` binding lists, and `fn`/`defn` parameter
vectors.

Significant children are counted after dropping `#_`; a `#?@` node counts as
zero and a `#?` node as one. That is a blind spot: a `#?@` splice of an odd
number of forms is invisible, so parity is a heuristic and cannot prove a
`.cljc` binding vector valid. Pass `--feature :clj` to scan only the matching
reader-conditional branch.

Parity is scanned before and after the edit and compares positions. Before-edit
positions are mapped through the edited span, so a violation that only moves
with the edit is not new. An edit that adds a violation at a new position is
exit 1 and nothing is written; the message names the first new position.
Pre-existing violations print as warnings and do not block, even when the edit
shifts their line.

In a pair collection, `insert --before` anchors the key and `insert --after`
the value; `remove` anchors the key. The other side is exit 5 with
`; hint: anchor the key` or `; hint: anchor the value`. `append` must add a
whole pair; parity is scanned for `.clj`, `.cljs`, and `.cljc` only, so an
`.edn` file takes any append.
