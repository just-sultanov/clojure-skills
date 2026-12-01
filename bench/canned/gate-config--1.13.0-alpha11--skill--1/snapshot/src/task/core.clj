(ns task.core)

(defn required-config
  "Return [host port]; checked destructuring raises the missing key."
  [m]
  (let [{:keys! [host port]} m]
    [host port]))
