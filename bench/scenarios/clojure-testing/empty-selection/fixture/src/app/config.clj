(ns app.config)

(defn parse-config [m]
  [(:host m) (:port m)])

(defn label [x]
  (str x))

(defn merge-config [base override]
  (merge base override))
