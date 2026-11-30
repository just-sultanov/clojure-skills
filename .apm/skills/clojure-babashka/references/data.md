# Data formats

Reading and writing JSON, YAML, EDN, CSV, XML, and transit with the libraries
already in the binary. HTTP bodies are in [http.md](http.md); files are in
[fs.md](fs.md).

## Ground rules

- **Choose the format by the contract.** EDN for Clojure-to-Clojure values,
  JSON for other services, transit for typed data between Clojure processes,
  and CSV/XML only when the format is fixed by someone else.
- **Never parse untrusted input with `clojure.core/read-string`.** It can
  evaluate code. Use `clojure.edn/read-string` or a format parser.
- **YAML is not EDN.** Parse unsafe tags only when the source is trusted; the
  default rejects them.
- **A parser returns data, not a schema.** Validate required keys and types
  after parsing; the format parser does not know the contract.
- **Close a stream.** The stream-based readers and writers own a file handle.

## JSON

`cheshire.core` is built in. In `-e` it has the `json` alias in `user`; in a
file require it explicitly.

```clojure
(require '[cheshire.core :as json])

(json/parse-string "{\"a\":1}")
;;=> {"a" 1}

(json/parse-string "{\"a\":{\"b\":1}}" true)
;;=> {:a {:b 1}}

(json/generate-string {:a 1 :b [2 3]})
;;=> "{\"a\":1,\"b\":[2,3]}"
```

- The second `parse-string` argument `true` keywordizes keys at every level;
  `false` or omitted leaves strings.
- `json/parse-stream` and `json/generate-stream` avoid holding the whole
  document in memory when the shape allows it.
- `json/generate-string` options include `:pretty`; pass the options map as the
  second argument:

  ```clojure
  (json/generate-string {:a 1} {:pretty true})
  ;;=> "{\n  \"a\" : 1\n}"
  ```

## YAML

`clj-yaml.core` is built in when `bb describe` reports `:feature/yaml true`.

```clojure
(require '[clj-yaml.core :as yaml])

(yaml/parse-string "name: bb\nports:\n  - 8080\n")
;;=> #ordered/map ([:name "bb"] [:ports (8080)])

(yaml/generate-string {:name "bb" :ports [8080]})
;;=> "name: bb\nports: [8080]\n"
```

- Keys become keywords by default; `:keywords false` keeps strings, and
  `:key-fn` gives full control.
- The result is an ordered map; it behaves as a map, and the order is
  preserved.
- For untrusted YAML, leave `:unsafe` false (the default), set
  `:allow-duplicate-keys false`, and keep the nesting and size limits.
- `:load-all true` parses a multi-document stream into a sequence, not a
  vector; wrap it in `vec` when an index or `conj` at the end matters.

## EDN

```clojure
(require '[clojure.edn :as edn])

(edn/read-string "{:a 1 :b [2 3]}")
;;=> {:a 1 :b [2 3]}

(pr-str {:a 1})
;;=> "{:a 1}"
```

- `clojure.edn/read-string` does not evaluate `#=` and does not run arbitrary
  reader macros.
- Custom tagged literals use the options map:

  ```clojure
  (edn/read-string {:readers {'my/tag (fn [v] [:tag v])}}
                   "#my/tag 1")
  ```

- `edn/read` with an options map is the streaming form; `:eof` names the
  sentinel for the end of input.
- `pr-str` is the writer for EDN; do not use `str` on a collection.

## CSV

```clojure
(require '[clojure.data.csv :as csv]
         '[clojure.java.io :as io])

(csv/read-csv "a,b\n1,2\n")
;;=> (["a" "b"] ["1" "2"])

(with-open [w (io/writer "out.csv")]
  (csv/write-csv w [["a" "b"] ["1" "2"]]))
```

- Cells are strings; parse numbers and dates after reading.
- `:separator` changes the delimiter; the default is a comma.
- The reader consumes a `Reader` or a string; the writer takes a `Writer`.

## XML

```clojure
(require '[clojure.data.xml :as xml])

(xml/parse-str "<a><b>1</b></a>")
;;=> #xml/element{:tag :a :content [#xml/element{:tag :b :content ["1"]}]}

(xml/emit-str (xml/sexp-as-element [:a [:b "1"]]))
;;=> "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a><b>1</b></a>"
```

- `parse-str` returns `:tag`, `:attrs`, and `:content`; walk it as data.
- `sexp-as-element` builds an element from a hiccup-like vector; `emit-str`
  writes it.
- Namespaces, attributes, and mixed content are in the element map; inspect
  the parsed value before writing a selector.

## Transit

```clojure
(require '[cognitect.transit :as t])

(def out (java.io.ByteArrayOutputStream.))
(t/write (t/writer out :json) {:a 1})
(str out)                                  ; "[\"^ \",\"~:a\",1]"

(t/read (t/reader (java.io.ByteArrayInputStream. (.toByteArray out)) :json))
;;=> {:a 1}
```

- `:json` is the compact form; `:json-verbose` is easier to inspect.
- Transit preserves Clojure types that JSON flattens; use it between Clojure
  services, not as a public API format.
- Custom handlers are registered with `t/write-handler` and `t/read-handler`;
  keep them in one namespace so both ends agree.

## Choosing

| Data                                             | Format  |
| ------------------------------------------------ | ------- |
| a Clojure config or a Clojure-to-Clojure message | EDN     |
| another service or a browser                     | JSON    |
| typed Clojure data over the wire                 | transit |
| a spreadsheet export or import                   | CSV     |
| a document format fixed by another system        | XML     |

If two formats fit, prefer the one the other side already reads. Do not add a
second JSON library when `cheshire.core` is built in.
