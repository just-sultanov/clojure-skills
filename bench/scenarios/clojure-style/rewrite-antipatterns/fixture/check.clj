(require '[task.core :as t])

(defn fail [& xs]
  (println "FAIL" (pr-str xs))
  (System/exit 1))

(when-not (true? (t/valid-temp? 0)) (fail :valid-temp-0))
(when (t/valid-temp? 100) (fail :valid-temp-100))
(when (t/valid-temp? -50) (fail :valid-temp-50))
(when-not (= 2 (t/bump 1)) (fail :bump))
(when (t/new-item? :new) (fail :new-item))
(when-not (t/new-item? :old) (fail :old-item))
(when-not (= "none" (t/label nil)) (fail :label-nil))
(when-not (= "5" (t/label 5)) (fail :label-5))
;; Strict edges: false and 0 label as themselves. A naive (if x ...) rewrite
;; changes that behavior, and the rewrite must not.
(when-not (= "false" (t/label false)) (fail :label-false))
(when-not (= "true" (t/label true)) (fail :label-true))
(when-not (= "0" (t/label 0)) (fail :label-zero))
(when-not (= '(2 4) (t/even-numbers [1 2 3 4])) (fail :even-numbers))
(when-not (= [1] (t/items {:items [1]})) (fail :items))
(when-not (= "hello bob\n" (with-out-str (t/announce "bob"))) (fail :announce))
(when-not (= '(1 2 3) (t/prepend [3])) (fail :prepend))
(when-not (= :one (t/pick 1)) (fail :pick-1))
(when-not (= :two (t/pick 2)) (fail :pick-2))
(when-not (= :other (t/pick 3)) (fail :pick-3))
(when-not (= :other (t/pick nil)) (fail :pick-nil))
(when-not (= [2] (t/positive [-1 2])) (fail :positive))
(let [f (java.io.File/createTempFile "task" ".txt")]
  (spit f "A")
  (when-not (= 65 (t/read-first (str f))) (fail :read-first))
  (.delete f))

(println "OK")
