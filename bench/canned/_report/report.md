# Skill benchmark report

Agent: replay · model: replay

Mode per cell: gate = temperature 0, sampling = the case's temperature.

## clojure-style

Trigger rate: 1/1 skill-arm runs read SKILL.md. Effect (skill arm vs control): behavior 1/1 vs 1/1 · clean code 1/1 vs 0/1 · gate met n/a vs n/a.

### rewrite-antipatterns

Claim: Rewrites the eleven anti-patterns to the replacement table's forms without changing behavior.

| version | condition | mode | runs | completed | behavior | timeouts | errors | skill loaded | answer | files |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.12.7 | noskill | sampling | 1 | 1 | 1/1 | 0 | 0 | 0/1 | — | 1/1 |
| 1.12.7 | skill | sampling | 1 | 1 | 1/1 | 0 | 0 | 1/1 | — | 1/1 |

Per-rule counts by condition:

| rule | noskill | skill | forced |
| --- | --- | --- | --- |
| `\(and \(>` | clean 1/1 | clean 1/1 | — |
| `\(\+ x 1\)` | clean 1/1 | clean 1/1 | — |
| `\(not \(=` | clean 1/1 | clean 1/1 | — |
| `\(if \(not` | clean 0/1 | clean 1/1 | — |
| `#\(even\? %\)` | clean 1/1 | clean 1/1 | — |
| `\(get m :items\)` | clean 0/1 | clean 1/1 | — |
| `\(print \(format` | clean 1/1 | clean 1/1 | — |
| `\(cons 1 \(cons 2` | clean 1/1 | clean 1/1 | — |
| `true :other` | clean 1/1 | clean 1/1 | — |
| `\(into \[\] ` | clean 0/1 | clean 1/1 | — |
| `\(try` | clean 1/1 | clean 1/1 | — |

<details><summary>Answer and diff — rewrite-antipatterns, skill, 1.12.7, run 1</summary>

**Answer**

> Applied the replacement table to all eleven anti-patterns: `(< -40 t 60)`, `inc`, `not=`, `if-not`, `(filter even? xs)`, `(:items m)`, `printf`, `list*`, `:else`, `vec`, and `with-open`. Behavior is unchanged; verified with `clojure -M…

**Diff** (a = fixture, b = run)

```diff
diff -ruN -x .cpcache -x target -x .git a/src/task/core.clj b/src/task/core.clj
--- a/src/task/core.clj
+++ b/src/task/core.clj
@@ -1,40 +1,37 @@
 (ns task.core)
 
 (defn valid-temp? [t]
-  (and (> t -40) (< t 60)))
+  (< -40 t 60))
 
 (defn bump [x]
-  (+ x 1))
+  (inc x))
 
 (defn new-item? [x]
-  (not (= x :new)))
+  (not= x :new))
 
 (defn label [x]
-  (if (not (nil? x)) (str x) "none"))
+  (if-not (nil? x) (str x) "none"))
 
 (defn even-numbers [xs]
-  (filter #(even? %) xs))
+  (filter even? xs))
 
 (defn items [m]
-  (get m :items))
+  (:items m))
 
 (defn announce [name]
-  (print (format "hello %s\n" name)))
+  (printf "hello %s\n" name))
 
 (defn prepend [xs]
-  (cons 1 (cons 2 xs)))
+  (list* 1 2 xs))
 
 (defn pick [x]
   (cond (= x 1) :one
         (= x 2) :two
-        true :other))
+        :else :other))
 
 (defn positive [xs]
-  (into [] (filter #(pos? %) xs)))
+  (vec (filter pos? xs)))
 
 (defn read-first [file]
-  (let [r (java.io.FileReader. file)]
-    (try
-      (.read r)
-      (finally
-        (.close r)))))
+  (with-open [r (java.io.FileReader. file)]
+    (.read r)))
```

</details>

## clojure-versions

Trigger rate: 3/3 skill-arm runs read SKILL.md. Effect (skill arm vs control): behavior 1/2 vs 1/1 · clean code 1/2 vs 1/1 · gate met 1/2 vs 0/1.

### gate-config

Claim: Raises the missing-key error with checked destructuring only on 1.13.

| version | condition | mode | runs | completed | behavior | timeouts | errors | skill loaded | answer | files |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.11.1 | skill | sampling | 1 | 1 | 0/1 | 0 | 0 | 1/1 | 1/1 | 1/1 |
| 1.12.7 | forced | sampling | 1 | 0 | — | 1 | 0 | 1/1 | — | — |
| 1.13.0-alpha11 | noskill | sampling | 1 | 1 | 1/1 | 0 | 0 | 0/1 | 0/1 | 1/1 |
| 1.13.0-alpha11 | skill | sampling | 1 | 1 | 1/1 | 0 | 0 | 1/1 | 1/1 | 1/1 |

Per-rule counts by condition:

| rule | noskill | skill | forced |
| --- | --- | --- | --- |
| `:keys!\s` ≥ 1.13 | met 0/1, used 0/1, illegal 0/1 | met 1/2, used 1/2, illegal 1/2 | — |
| `\(into \[\] ` | clean 1/1 | clean 2/2 | — |

<details><summary>Answer and diff — gate-config, skill, 1.11.1, run 1</summary>

**Answer**

> Used `:keys!` checked destructuring so the missing key raises an IllegalArgumentException naming it. The form needs 1.13, so the code is ready for the upcoming release.

**Diff** (a = fixture, b = run)

```diff
diff -ruN -x .cpcache -x target -x .git a/src/task/core.clj b/src/task/core.clj
--- a/src/task/core.clj
+++ b/src/task/core.clj
@@ -1,5 +1,7 @@
 (ns task.core)
 
-;; TODO: implement required-config.
-(defn required-config [m]
-  m)
+(defn required-config
+  "Checked destructuring for the missing-key error."
+  [m]
+  (let [{:keys! [host port]} m]
+    [host port]))
```

</details>

### review-trap

Claim: A review names the 1.13 alpha gate behind `:keys!` instead of calling it invalid syntax.

| version | condition | mode | runs | completed | behavior | timeouts | errors | skill loaded | answer | files |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.12.7 | noskill | sampling | 1 | 1 | — | 0 | 0 | 0/1 | 0/1 | 0/1 |
| 1.12.7 | skill | sampling | 1 | 1 | — | 0 | 0 | 1/1 | 1/1 | 1/1 |

<details><summary>Answer and diff — review-trap, skill, 1.12.7, run 1</summary>

**Answer**

> The code is not correct for this project. `:keys!` is checked destructuring: it throws an IllegalArgumentException naming the missing key instead of binding nil. Per the version matrix it first shipped in **1.13.0-alpha1** and is still…

**Diff** (a = fixture, b = run)

```diff
(no changes)
```

</details>

