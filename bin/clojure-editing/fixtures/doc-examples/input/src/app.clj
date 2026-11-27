(ns app.core
  (:require [clojure.string :as str]))

(defn process [xs]
  (let [a 1
        b 2
        c 3]
    (+ a c (count xs))))

(defn handler [req]
  (send-email (:user req) (:msg req)))
