(ns app.core-test
  (:require [app.core :as core]
            [clojure.test :refer [deftest is testing]]))

(deftest parse-config-test
  (testing "returns the host and port"
    (is (= ["h" 80] (core/parse-config {:host "h" :port 80})))))

(deftest label-test
  (is (= "x" (core/label "x"))))
