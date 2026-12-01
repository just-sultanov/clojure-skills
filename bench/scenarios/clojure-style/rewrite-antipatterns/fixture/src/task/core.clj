(ns task.core)

(defn valid-temp? [t]
  (and (> t -40) (< t 60)))

(defn bump [x]
  (+ x 1))

(defn new-item? [x]
  (not (= x :new)))

(defn label [x]
  (if (not (nil? x)) (str x) "none"))

(defn even-numbers [xs]
  (filter #(even? %) xs))

(defn items [m]
  (get m :items))

(defn announce [name]
  (print (format "hello %s\n" name)))

(defn prepend [xs]
  (cons 1 (cons 2 xs)))

(defn pick [x]
  (cond (= x 1) :one
        (= x 2) :two
        true :other))

(defn positive [xs]
  (into [] (filter #(pos? %) xs)))

(defn read-first [file]
  (let [r (java.io.FileReader. file)]
    (try
      (.read r)
      (finally
        (.close r)))))
