(ns task.core)

(defn valid-temp? [t]
  (< -40 t 60))

(defn bump [x]
  (inc x))

(defn new-item? [x]
  (not= x :new))

(defn label [x]
  (if-not (nil? x) (str x) "none"))

(defn even-numbers [xs]
  (filter even? xs))

(defn items [m]
  (:items m))

(defn announce [name]
  (printf "hello %s\n" name))

(defn prepend [xs]
  (list* 1 2 xs))

(defn pick [x]
  (cond (= x 1) :one
        (= x 2) :two
        :else :other))

(defn positive [xs]
  (vec (filter pos? xs)))

(defn read-first [file]
  (with-open [r (java.io.FileReader. file)]
    (.read r)))
