(ns app.core)

(defn parse-config [m]
  [(:host m) (:port m)])

(defn label [x]
  (str x))
