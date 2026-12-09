(do (defn f
  [x]
  #?(:clj  (inc x)
     :cljs (dec x))))
