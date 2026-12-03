(ns app.config-test
  (:require [app.config :as config]
            [clojure.test :refer [deftest is testing]]))

(deftest parse-config-test
  (testing "returns the host and port"
    (is (= ["h" 80] (config/parse-config {:host "h" :port 80})))))

(deftest label-test
  (is (= "x" (config/label "x"))))

(deftest merge-config-test
  (is (= {:a 1 :b 2} (config/merge-config {:a 1} {:b 2}))))
