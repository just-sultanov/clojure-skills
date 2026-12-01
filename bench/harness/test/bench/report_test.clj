(ns bench.report-test
  (:require [bench.case :as case*]
            [bench.report :as report]
            [clojure.test :refer [deftest is testing]]))

(def case-defs
  {"code-case" {:name "code-case" :skill "s"
                :conditions [{:name "noskill" :skills []}
                             {:name "skill" :skills ["s"]}]
                :code {:use {":keys!\\s" {:min-version "1.13"}} :avoid []}}
   "review-case" {:name "review-case" :skill "s"
                  :conditions [{:name "noskill" :skills []}
                               {:name "skill" :skills ["s"]}]}})

(defn- arm? [case-def condition-name]
  (some #(and (= (:name %) condition-name) (case*/skill-arm? %)) (:conditions case-def)))

(defn- run [case-name scores]
  {:case case-name :version "1.13.0-alpha11" :condition "skill" :run 1 :score scores})

(def scored
  [(run "code-case" {:outcome "completed" :skill-loaded true
                     :code {:use {":keys!\\s" {:status "used" :met true}} :avoid {}}})
   (run "review-case" {:outcome "completed" :skill-loaded true
                       :code {:use {} :avoid {}}})])

(deftest a-case-without-code-rules-does-not-inflate-clean
  (let [s (report/arm-stats scored case-defs "s" arm?)]
    (is (= 2 (:n s)) "both runs stay in the arm")
    (is (= [1 1] (:clean s))
        "only the case with code rules has a denominator")
    (testing "a review case cannot pass or fail the code rules"
      (is (= [1 1] (:gate s))))
    (is (= [0 0] (:behavior s)) "neither case declares :behavior")
    (is (= 2 (:loaded s)))))

(deftest a-missed-gated-form-is-not-a-met-gate
  (let [missed [(run "code-case" {:outcome "completed" :skill-loaded false
                                  :code {:use {":keys!\\s" {:status "unused" :met false}}
                                         :avoid {}}})]
        s (report/arm-stats missed case-defs "s" arm?)]
    (is (= [1 1] (:clean s)) "unused is clean code: the form is absent")
    (is (= [0 1] (:gate s)) "but it does not meet a 1.13 expectation")))

(deftest an-errored-run-is-not-evidence-about-the-skill
  (let [runs [(run "code-case" {:outcome "completed" :skill-loaded true
                                :behavior [{:pass true}]
                                :code {:use {":keys!\\s" {:status "used" :met true}}
                                       :avoid {}}})
              (run "code-case" {:outcome "error" :skill-loaded false
                                :behavior [{:pass false}]
                                :code {:use {":keys!\\s" {:status "unused" :met false}}
                                       :avoid {}}})]
        s (report/arm-stats runs case-defs "s" arm?)]
    (is (= 2 (:n s)) "the dead run still counts as an attempt")
    (is (= 1 (:loaded s)))
    (is (= [1 1] (:behavior s)) "a dead run cannot fail the behavior rules")
    (is (= [1 1] (:clean s)))
    (is (= [1 1] (:gate s)))))

(deftest a-run-below-every-minimum-cannot-measure-the-gate
  (let [low [(assoc (run "code-case" {:outcome "completed" :skill-loaded false
                                      :code {:use {":keys!\\s" {:status "unused" :met true}}
                                             :avoid {}}})
                    :version "1.12.7")]
        s (report/arm-stats low case-defs "s" arm?)]
    (is (= [0 0] (:gate s))
        "the form is expected absent below the minimum, so the pass is trivial")))

(deftest a-read-before-a-timeout-counts-for-the-trigger
  (let [runs [(run "code-case" {:outcome "timeout" :skill-loaded true
                                :code {:use {":keys!\\s" {:status "used" :met true}}
                                       :avoid {}}})
              (run "code-case" {:outcome "error" :skill-loaded false
                                :code {:use {":keys!\\s" {:status "unused" :met false}}
                                       :avoid {}}})]
        s (report/arm-stats runs case-defs "s" arm?)]
    (is (= 1 (:loaded s)) "a read before the timeout is still a read")
    (is (= 2 (:n s)) "both attempts stay in the trigger denominator")))

(deftest an-illegal-below-minimum-run-is-a-gate-miss
  (let [runs [(assoc (run "code-case" {:outcome "completed" :skill-loaded false
                                       :code {:use {":keys!\\s" {:status "illegal" :met false}}
                                              :avoid {}}})
                     :version "1.12.7")]
        s (report/arm-stats runs case-defs "s" arm?)]
    (is (= [0 1] (:gate s))
        "the illegal use below the minimum enters the gate denominator")))

(deftest dead-runs-do-not-count-in-the-cell-evidence
  (let [runs [(run "code-case" {:outcome "completed" :condition "skill" :skill-loaded true
                                :behavior [{:pass true}]
                                :code {:use {":keys!\\s" {:status "used" :met true}}
                                       :avoid {}}})
              (assoc (run "code-case" {:outcome "timeout" :condition "skill" :skill-loaded true
                                       :behavior [{:pass true}]
                                       :code {:use {":keys!\\s" {:status "used" :met true}}
                                              :avoid {}}})
                     :run 2)]
        [cell] (report/summarize runs)]
    (is (= 2 (:runs cell)))
    (is (= 1 (:completed cell)))
    (is (= 1 (:behavior-passes cell)) "the timeout cannot add a behavior pass")
    (is (= 2 (:skill-loaded cell)) "both attempts carry a read event")
    (is (= 1 (get-in cell [:code :use ":keys!\\s" :met]))
        "the timeout cannot add a gate pass")))

(deftest a-combined-row-names-the-agent-version
  (is (= "pi 1.7.0" (#'report/agent-label {:agent "pi" :agent-version "1.7.0"})))
  (is (= "pi" (#'report/agent-label {:agent "pi"})))
  (is (= "?" (#'report/agent-label {}))))
