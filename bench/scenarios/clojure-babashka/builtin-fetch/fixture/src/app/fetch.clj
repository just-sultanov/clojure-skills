(ns app.fetch
  (:require [clj-http.client :as http]))

(defn status [_]
  (let [r (http/get "https://example.com")]
    (println (:status r))))
