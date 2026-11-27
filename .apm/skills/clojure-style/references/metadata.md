# Metadata

What metadata to attach, where it binds, and which keys tools understand.

## Placement

Metadata binds to the form that follows it. Put it where you mean it.

```clojure
(def ^:private a {})   ; metadata on the var
(meta #'a)             ;=> {:private true}

(def a ^:private {})   ; metadata on the map value
(meta a)               ;=> {:private true}
```

Use the compact notation for boolean `true` flags: `^:private`, not
`^{:private true}`.

## Library metadata

Use metadata so tools and users can see API history.

```clojure
(def ^{:added "0.5"} foo 42)

(ns foo.bar
  "A useful namespace."
  {:added "0.8"})

(defn ^{:deprecated "0.5"
        :superseded-by "bar"} foo
  "Use `bar` instead."
  []
  (bar))
```

- `:added` — version a public API appeared in.
- `:changed` — version whose behaviour changed; use sparingly.
- `:deprecated` — version of deprecation, or `true` for unversioned software.
- `:superseded-by` — replacement name; qualify it when it lives elsewhere.
- `:see-also` — vector of related vars or namespaces.
- `:no-doc` — hide an internal namespace or var from generated API docs.
- `:style/indent` — CIDER-style indentation hint for a macro.

Omit the patch component in version metadata: `"0.5"`, not `"0.5.0"`.

Macro indentation hints are covered in [macros.md](macros.md); privacy and
naming are in [naming.md](naming.md).
