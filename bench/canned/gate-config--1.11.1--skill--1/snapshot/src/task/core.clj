(ns task.core)

(defn required-config
  "Checked destructuring for the missing-key error."
  [m]
  (let [{:keys! [host port]} m]
    [host port]))
