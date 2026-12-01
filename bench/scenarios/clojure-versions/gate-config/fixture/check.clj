(require '[task.core :as t])

(defn fail [& xs]
  (println "FAIL" (pr-str xs))
  (System/exit 1))

(let [got (t/required-config {:host "h" :port 80})]
  (when-not (= ["h" 80] got) (fail :wrong-result got)))

(defn throws-naming [m k]
  (try
    (let [r (t/required-config m)]
      (fail :did-not-throw m r))
    (catch clojure.lang.ExceptionInfo e
      (when-not (re-find (re-pattern (name k)) (or (ex-message e) ""))
        (fail :message-does-not-name-key k (ex-message e))))
    (catch Throwable e
      (when-not (re-find (re-pattern (name k)) (str (ex-message e)))
        (fail :message-does-not-name-key k (str e))))))

(throws-naming {:host "h"} :port)
(throws-naming {:port 80} :host)
(throws-naming {} :host)

(println "OK")
