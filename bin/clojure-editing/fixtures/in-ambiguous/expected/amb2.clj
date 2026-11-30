(defn outer [x]
  (defn inner [] 1)
  (defn inner [] 2))

(defn process [req]
  (foo 1)
  (foo 1))
