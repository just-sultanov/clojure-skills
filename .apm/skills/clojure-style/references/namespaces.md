# Namespaces

The `ns` form, aliases, and file layout. The `:import` clause and Java class
names are JVM-specific; for other dialects, see [dialects.md](dialects.md).

## One file per namespace

Use one file per namespace and one namespace per file. Do not use `in-ns` or
a second `ns` form to host another namespace in the same file.

## Names

- Avoid single-segment namespaces in libraries; use `project.module` or
  `organization.project.module`.
- Use `project.core` only when the project has a single implementation
  namespace.
- Use `lisp-case` in compound segments: `bruce.project-euler`.
- Avoid more than five segments.

## Shape

Start every namespace with a comprehensive `ns` form. List `:refer-clojure`,
then `:require`, then `:import`.

```clojure
(ns examples.ns
  (:refer-clojure :exclude [next replace remove])
  (:require [clojure.string :as str :refer [blank?]])
  (:import java.util.Date))
```

With several dependencies, put each on its own line. This sorts cleanly and
keeps diffs small.

```clojure
(ns examples.ns
  (:require
   [clojure.java.shell :as sh]
   [clojure.set :as set]
   [clojure.string :as str :refer [blank?]])
  (:import
   java.text.SimpleDateFormat
   java.util.Date
   [java.util.concurrent Executors
                         LinkedBlockingQueue]))
```

Sort requirements and imports alphabetically.

## Require forms

Prefer `:as` over `:refer` over `:refer :all`, and `:require` over `:use`.
Treat `:use` as deprecated for new code.

```clojure
;; good
(:require [clojure.zip :as zip])
(:require [clojure.zip :refer [lefts rights]])

;; acceptable when warranted
(:require [clojure.zip :refer :all])

;; bad
(:use clojure.zip)
```

## Idiomatic aliases

Use the established alias when one exists. Do not spell out the full namespace
segment.

| Namespace                | Alias    |
| ------------------------ | -------- |
| `clojure.datafy`         | `datafy` |
| `clojure.edn`            | `edn`    |
| `clojure.java.io`        | `io`     |
| `clojure.math`           | `math`   |
| `clojure.set`            | `set`    |
| `clojure.walk`           | `walk`   |
| `clojure.zip`            | `zip`    |
| `clojure.core.async`     | `async`  |
| `clojure.data.csv`       | `csv`    |
| `clojure.data.xml`       | `xml`    |
| `clojure.tools.cli`      | `cli`    |
| `clojure.java.shell`     | `sh`     |
| `clojure.pprint`         | `pp`     |
| `clojure.spec.alpha`     | `s`      |
| `clojure.string`         | `str`    |
| `clojure.core.matrix`    | `mat`    |
| `clojure.tools.logging`  | `log`    |
| `clojure.core.protocols` | `p`      |
| `clojure.core.reducers`  | `r`      |
| `cheshire.core`          | `json`   |
| `clj-yaml.core`          | `yaml`   |
| `clj-http.client`        | `http`   |
| `hugsql.core`            | `sql`    |
| `java-time`              | `time`   |
| `next.jdbc`              | `jdbc`   |

`clojure.string` may coexist with `clojure.core/str`; the alias `str` does not
shadow the function.

When both `clojure.data.xml` and `clojure.xml` are required, keep `data.xml`
for the former to stay unique; the derivation example below shows that case.

## Deriving an alias

For namespaces without an established alias, apply three rules in order:

1. Drop leading segments.
2. Keep enough trailing segments to stay unique.
3. Drop redundant words such as `core` and `clj`.

```clojure
[clojure.java.io :as io]
[clojure.reflect :as reflect]

[clojure.data.xml :as data.xml]
[clojure.xml :as xml]

[clj-time.core :as time]
[clj-time.format :as time.format]
```

Aliases may contain dots. Use one scheme consistently across the project:
`clojure.string` is `str` everywhere, never `str` in one namespace and
`string` in another.
