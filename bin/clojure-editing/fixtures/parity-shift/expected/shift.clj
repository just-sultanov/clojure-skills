(ns shift)

(defn bump [xs] (mapv (fn [x] (inc x)) xs))

(defn broken [x]
  (let [a 1] a))