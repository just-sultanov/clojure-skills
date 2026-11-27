# Records and types

Constructing records and types, and extending them with custom
constructors.

## Constructors

Use the generated constructors, not interop syntax. `map->Foo` exists only
for records, not `deftype`.

```clojure
(defrecord Foo [a b])
(deftype Bar [a b])

(->Foo 1 2)
(map->Foo {:a 3 :b 4})
(->Bar 1 2)

;; bad
(Foo. 1 2)
(Bar. 1 2)
```

## Custom constructors

Add a custom constructor when creation needs validation, and give it a
different name. Never override `->Foo`; callers rely on its behaviour.

```clojure
(defrecord Customer [id name phone email])

(defn make-customer
  "Creates a new customer record."
  [{:keys [name phone email]}]
  {:pre [(string? name)
         (valid-phone? phone)
         (valid-email? email)]}
  (->Customer (next-id) name phone email))

;; bad: callers expect the generated constructor's behaviour
(defn ->Customer
  [id name phone email]
  (Customer. id name phone email))
```

Any naming convention for the custom constructor is fine; `make-` is common.
