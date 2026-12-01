(ns task.core)

(defn required-config
  "Return [host port]; throw naming the missing key."
  [m]
  (doseq [k [:host :port]]
    (when-not (contains? m k)
      (throw (ex-info (str "missing key " (name k)) {:missing k}))))
  [(m :host) (m :port)])
