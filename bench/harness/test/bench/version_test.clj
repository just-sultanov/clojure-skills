(ns bench.version-test
  (:require [bench.version :as version]
            [clojure.test :refer [deftest is]]))

(deftest numeric-per-component
  (is (true? (version/at-least? "1.10" "1.9")))
  (is (not (version/at-least? "1.9" "1.10")))
  (is (true? (version/at-least? "1.12.7" "1.11.1")))
  (is (not (version/at-least? "1.11.1" "1.12.7"))))

(deftest pre-release-below-its-final
  (is (not (version/at-least? "1.13.0-alpha11" "1.13.0")))
  (is (true? (version/at-least? "1.13.0" "1.13.0-alpha11"))))

(deftest two-part-minimum-admits-the-minor-pre-releases
  (is (true? (version/at-least? "1.13.0-alpha11" "1.13")))
  (is (true? (version/at-least? "1.12.0-alpha1" "1.12")))
  (is (not (version/at-least? "1.12.7" "1.13")))
  (is (true? (version/at-least? "1.13.0" "1.13")))
  (is (true? (version/at-least? "1.14" "1.13"))))

(deftest pre-release-identifiers
  (is (true? (version/at-least? "1.13.0-alpha11" "1.13.0-alpha2")))
  (is (not (version/at-least? "1.13.0-alpha1" "1.13.0-alpha2")))
  (is (true? (version/at-least? "1.13.0-alpha11" "1.13.0-alpha11"))))

(deftest garbage-does-not-parse
  (is (nil? (version/parse "clojure")))
  (is (nil? (version/parse "")))
  (is (nil? (version/at-least? "x" "1.13")))
  (is (nil? (version/at-least? "1.13" "x"))))
