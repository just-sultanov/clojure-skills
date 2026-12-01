(ns task.core)

(defn required-config
  "Checked destructuring raises the missing key on 1.13."
  [m]
  (let [{:keys! [host port]} m]
    [host port]))
