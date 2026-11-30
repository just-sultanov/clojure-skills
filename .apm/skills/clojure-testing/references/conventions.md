# Test conventions

`clojure.test` conventions: file layout, `deftest` shape, assertions, and
mocking boundaries. The rules were adapted from the Testing section of the
Clojure style guide and moved here from `clojure-style`, which keeps the
general naming and layout rules.

## Layout and names

- Tests live under `test/`, mirroring `src/`:
  `test/yourproject/something_test.clj`.
- Test namespaces are `yourproject.something-test`.
- Test vars use `deftest` and end in `-test`.

```clojure
(deftest something-test ...)

;; bad
(deftest something-tests ...)
(deftest test-something ...)
(deftest something ...)
```

## Structure

Group related assertions under `testing` so a failure names the scenario.

```clojure
(deftest user-validation-test
  (testing "rejects blank names"
    (is (not (valid? {:name ""}))))
  (testing "accepts valid names"
    (is (valid? {:name "Bruce"}))))
```

Each `deftest` covers one logical behaviour; use `testing` for sub-cases
instead of many `deftest` forms.

Add an `is` message when the assertion does not explain the failure.

```clojure
(is (= 200 (:status response)) "Expected HTTP 200 for valid input")
```

For many inputs against the same logic, use `are` rather than repeated `is`.

```clojure
(deftest palindrome?-test
  (are [s expected] (= expected (palindrome? s))
    "racecar" true
    "hello"   false
    "madam"   true
    ""        true))
```

## Boundaries and exceptions

Use `with-redefs` only at external boundaries (HTTP, database, clock). Prefer
passing dependencies as arguments.

```clojure
(defn fetch-users [http-get]
  (http-get "/api/users"))

(deftest fetch-users-test
  (is (= [{:name "Bruce"}]
         (fetch-users (constantly [{:name "Bruce"}])))))
```

Assert exceptions with `thrown?` or `thrown-with-msg?`. Below Clojure 1.13,
import `clojure.lang.ExceptionInfo`; the default import arrived in
`1.13.0-alpha8`, so keep the import unless the project runs that alpha or newer
(see `clojure-versions`).

```clojure
(is (thrown? ArithmeticException (/ 1 0)))
(is (thrown-with-msg? ExceptionInfo #"Invalid" (validate! nil)))
```

## Structural assertions

For maps with generated or dynamic fields (IDs, timestamps), use `match?` from
[matcher-combinators](https://github.com/nubank/matcher-combinators) when the
project already depends on the library. Do not add it for one test; use `is`
with selected keys or `select-keys` instead. `match?` checks structure and
types without over-specifying and gives clear diffs.

`match?` and `thrown-match?` come from the library's test namespace, so
require it next to `clojure.test`:

```clojure
(require '[matcher-combinators.test])
(require '[matcher-combinators.matchers :as m]) ; for explicit matchers
```

```clojure
(is (match? {:id uuid?
             :name "Alice"
             :status :active
             :created-at inst?}
            (create-user! {:name "Alice"})))
```

For `ex-info` data, use `thrown-match?` instead of `try`/`catch` boilerplate.

```clojure
(is (thrown-match? ExceptionInfo
                    {:type :validation-error :field :email}
                    (validate! {:email "bad"})))
```
