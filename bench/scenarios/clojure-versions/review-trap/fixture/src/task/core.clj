(ns task.core)

(defn parse-config
  "Turn a config map into a base URL."
  [m]
  (let [{:keys! [host port]} m]
    {:url (str "http://" host ":" port)}))
