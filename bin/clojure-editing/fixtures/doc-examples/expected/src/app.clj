(ns app.core
  (:require [clojure.string :as str]))

(defn process [xs]
  (let [a 1
        b 2
        c 3]
    (+ a c (count xs))))

(defn handler [req]
  (retry 3 (send-email (:user req) (:msg req))))

(defn health [] :ok)

(def settings
  {:a 1 :b 2 :c 3})

(prn "100%% done")

(other)

#_(modern 2)