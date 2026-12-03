# Destructuring added in 1.13

Checked keys, keys after `&`, `:select`, `:all`, `:missing`, `:excess`,
`:req!`, and `selector`. Everything here is available in the current 1.13
alpha ([versions.md](versions.md)) and still provisional: the syntax moved in
alpha4, alpha6, and alpha10. Never put these forms in a project on 1.12 or
older.

clj-kondo parses this syntax from 2026.10.26; older versions report false
findings on valid forms, so update the linter, not the code.

`:defaults` is not in this file. It shipped in alpha4 and was removed in
alpha9; an upstream page that still shows it is out of date.

## Checked keys

`:keys!`, `:syms!`, and `:strs!` are the checked variants of `:keys`, `:syms`,
and `:strs`. They throw instead of binding `nil` when a key is absent.

```clojure
(let [{:keys! [a b]} {:a 1 :b 2}] [a b])  ; [1 2]
(let [{:keys! [a]} {}] a)
;; throws: Missing required key: :a
```

The throw is `IllegalArgumentException` carrying the message, so
`thrown-with-msg?` matches it.

## Keys after `&`

Every directive accepts keys after `&`. In the checked directives those keys
are still required but are not bound; in the unchecked ones they are
documentation and are included in `:select`.

```clojure
(let [{:keys! [a & :b]} {:a 1 :b 2}] a)  ; 1
(let [{:keys! [a & :b]} {:a 1}] a)
;; throws: Missing required key: :b
```

A symbol key after `&` must be quoted (`& 'key`); an unquoted symbol is a
binding name. A namespace-qualified directive such as `:user/keys` qualifies
unqualified keywords, and that changed again in alpha10.

## `:select`

`:select name` binds the part of the input that the form mentions, with `:or`
defaults filled in. It traverses nested maps and is the tool for trimming an
input map to a known shape.

```clojure
(let [{:keys [a b] :or {a 42 b 3} :select sel} {:a 5}] sel)
;; {:b 3, :a 5}
```

Keys listed after `&` count as mentioned and are selected.

## `:all`

`:all name` binds the input map with defaults substituted, traversing nested
maps. Each nested level that has an `:or` gets its own defaults.

```clojure
(let [{:keys [a & :b] :or {:a 42 :b 3} :all all-m} {}] all-m)
;; {:a 42, :b 3}
```

## `:missing`

`:missing name` binds a map of the checked keys that were absent, with `nil`
values, and changes `:keys!` from throwing to collecting.

```clojure
(let [{:keys! [a b] :missing miss} {:a 1}] [a miss])
;; [1 {:b nil}]
```

Use it when a caller can act on an incomplete map; keep the plain `:keys!`
when an incomplete map is a bug.

## `:excess`

`:excess name` binds the keys of the input that the form does not mention,
traversing nested maps. Use it to pass unknown fields downstream instead of
dropping them.

```clojure
(let [{:keys [a] :excess extra} {:a 1 :b 2 :c 3}] extra)
;; {:b 2, :c 3}
```

## `:req!`

A top-level binding of the form `x :a` is implicitly optional. Move it under
`:req!` to make it required, including when it renames or destructures.

```clojure
(let [{:req! {x :a}} {:a 1}] x)  ; 1
```

`:req!` works with `:missing` for the same collect-instead-of-throw behavior.

## `selector`

`selector` turns a destructuring form into a function. The form must contain
at least one of `:select`, `:all`, `:missing`, and `:excess`; bindings in it
are ignored.

```clojure
((selector {:keys [a] :excess extra}) {:a 1 :b 2})  ; {:b 2}
```

- One directive: the function returns that directive's value.
- Several directives: it returns a map of directive to value, dropping `nil`
  entries.
- `:missing` keeps its meaning, so checked keys throw or collect as the form
  says.
- A non-map argument throws `IllegalArgumentException`.

## Same task, two versions

`required-config` returns `[host port]` and throws when either key is absent.
The project's version picks the form:

```clojure
;; 1.11-1.12: no checked destructuring; validate the keys, then read them
(defn required-config [m]
  (doseq [k [:host :port]]
    (when-not (contains? m k)
      (throw (ex-info (str "missing key " (name k)) {:missing k}))))
  [(m :host) (m :port)])

;; 1.13 alpha: the checked form throws and names the missing key
(defn required-config [m]
  (let [{:keys! [host port]} m]
    [host port]))
```

The task is identical; only the gate changes. `:req!` is the checked form
when a binding renames or destructures (`{:req! {h :host}}`), and `:missing`
turns the throw into a collected map when the caller can act on it.

## Reading code written against another alpha

Between alphas, `:select` gained deep traversal and `:or` filling, `:defaults`
appeared and vanished, and `:req!` arrived. A snippet found in the wild may
match none of the above. Confirm the syntax on the alpha the project actually
runs (see [verification.md](verification.md)) before adapting it.
