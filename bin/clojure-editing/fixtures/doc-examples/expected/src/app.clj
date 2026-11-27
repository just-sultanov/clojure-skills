(ns app.core
  (:require [clojure.string :as str] [clojure.set :as set]))

(defn process [xs]
  (let [a 1
        c 3]
    (+ a c (count xs))))

(defn handler [req]
  (retry 3 (send-email (:user req) (:msg req))))

(defn health [] :ok)
