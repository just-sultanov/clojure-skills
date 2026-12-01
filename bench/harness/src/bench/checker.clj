(ns bench.checker
  "Validate the scenarios without a model, so a typo, a dropped release, a
  broken check or a bad regex fails here and not during a paid model run:
  parse every case.edn, resolve every version with clojure -Sdeps, prove
  each :behavior fails on the untouched fixture and passes on the solution
  (or trips a code rule), score every solution with the real scorer, and
  enforce the Coverage table of bench/readme.md."
  (:require [babashka.fs :as fs]
            [bench.case :as case*]
            [bench.scoring :as scoring]
            [bench.util :as u]
            [bench.version :as version]
            [clojure.edn :as edn]
            [clojure.string :as str]))

(defn resolve-version
  "One Clojure coordinate as the only dependency, prepare: a typo or a
  dropped release fails here."
  [dir v]
  (u/run-cmd ["clojure" "-Sdeps"
              (str "{:deps {org.clojure/clojure {:mvn/version \"" v "\"}}}")
              "-P"]
             {:dir dir :timeout 300}))

(defn parse-coverage-rows
  "The Coverage table of bench/readme.md, machine-read with the column
  shape Skill | Scenario | Verified by."
  [text]
  (->> (str/split-lines text)
       (drop-while #(not= "## Coverage" (str/trim %)))
       (rest)
       (drop-while str/blank?)
       (take-while #(str/starts-with? (str/trim %) "|"))
       (drop 2)
       (keep (fn [line]
               (let [cells (->> (str/split line #"\|") (rest) (map str/trim))]
                 (when (= 3 (count cells))
                   {:skill (str/replace (first cells) "`" "")
                    :scenario (str/replace (second cells) "`" "")
                    :verified (nth cells 2)}))))))

(defn- scenario-names
  "Case directories a skill has under bench/scenarios."
  [root skill]
  (let [d (fs/path (u/scenarios-dir root) skill)]
    (if (fs/exists? d)
      (->> (fs/list-dir d) (filter fs/directory?) (map #(str (fs/file-name %))) set)
      #{})))

(defn- skills [root]
  (->> (fs/list-dir (u/skills-dir root)) (filter fs/directory?)
       (map #(str (fs/file-name %))) set))

(defn check-coverage
  "Every skill has a row; every row carries a scenario, existing tests, or
  a deferral with a reason; every scenario appears in its skill's row."
  [root errors]
  (let [rows (parse-coverage-rows (slurp (str (fs/path root "bench" "readme.md"))))
        known (skills root)]
    (when (empty? rows)
      (swap! errors conj "bench/readme.md: no Coverage table to enforce"))
    (doseq [row rows]
      (if-not (contains? known (:skill row))
        (swap! errors conj (str "coverage: row names unknown skill " (pr-str (:skill row))))
        (let [s (:skill row)
              scenario (:scenario row)
              existing (scenario-names root s)]
          (if (str/starts-with? scenario "none:")
            (do
              (when (str/blank? (str/trim (subs scenario 5)))
                (swap! errors conj (str "coverage: " s " defers without a reason")))
              ;; A deferral must not hide scenarios that already exist under
              ;; bench/scenarios: that would drop them from the contract.
              (doseq [x existing]
                (swap! errors conj (str "coverage: " s " defers but has scenario " x))))
            (let [named (->> (str/split scenario #",") (map str/trim) set)]
              (doseq [n named
                      :when (not (contains? existing n))]
                (swap! errors conj (str "coverage: " s " names scenario " (pr-str n)
                                        " which does not exist")))
              (doseq [x existing
                      :when (not (contains? named x))]
                (swap! errors conj (str "coverage: scenario " s "/" x
                                        " is missing from the Coverage table"))))))))
    (doseq [s known
            :when (not (contains? (set (map :skill rows)) s))]
      (swap! errors conj (str "coverage: skill " s " has no Coverage row")))))

(defn stub-differs?
  "Does the untouched fixture already differ from the solution under the
  case's rules? A failed :behavior, an :avoid match, an illegal :use form or a
  missing expected :use form all count; without the last one a code-only gate
  case would be rejected as measuring nothing."
  [stub]
  (boolean
   (or (some (complement :pass) (:behavior stub))
       (some :violated (vals (get-in stub [:code :avoid])))
       (some #(or (= "illegal" (:status %)) (false? (:met %)))
             (vals (get-in stub [:code :use]))))))

(defn- check-case-version
  "One case on one version: materialize with and without the solution,
  prove the check discriminates, and score the solution."
  [c v errors tmp]
  (let [label (str (:label c) (when v (str " @ " v)))
        run-dir (fs/path tmp "run")
        sol-dir (fs/path tmp "sol")
        has-sol (case*/has-solution? c)]
    (u/clear-dir! run-dir)
    (u/clear-dir! sol-dir)
    (case*/materialize c v run-dir)
    (when (case*/contains-solution? run-dir)
      (swap! errors conj (str label ": materialized run directory contains a solution overlay")))
    (when (and (:behavior c) (not has-sol))
      (swap! errors conj (str label ": :behavior needs fixture/solution to prove the check can pass")))
    (when has-sol
      (case*/materialize-solution c v sol-dir)
      (let [stub (scoring/score c run-dir run-dir {:version v})
            sol (scoring/score c sol-dir run-dir {:version v})]
        (doseq [b (:behavior sol)]
          (when-not (:pass b)
            (swap! errors conj (str label ": solution does not pass :behavior '" (:command b) "'"))))
        (doseq [[re {:keys [min-version]}] (get-in c [:code :use])]
          (let [actual (get-in sol [:code :use re :status])
                expected (if (and v (version/at-least? v min-version)) "used" "unused")]
            (when-not (= actual expected)
              (swap! errors conj (str label ": solution :use " (pr-str re) " is " (pr-str actual)
                                      ", expected " (pr-str expected))))))
        (doseq [[re r] (get-in sol [:code :avoid])]
          (when (:violated r)
            (swap! errors conj (str label ": solution :avoid " (pr-str re) " matches"))))
        (doseq [[f r] (:files sol)]
          (when-not (:identical r)
            (swap! errors conj (str label ": solution changes :files entry " (pr-str f)))))
        (when-not (stub-differs? stub)
          (swap! errors conj (str label ": the check passes on the stub: it measures nothing")))))))

(defn- golden-run-cases
  "Case names the canned runs under bench/canned reference."
  [root]
  (let [td (u/canned-dir root)]
    (if-not (fs/exists? td)
      #{}
      (->> (fs/list-dir td)
           (filter fs/directory?)
           (keep (fn [entry]
                   (let [f (fs/path entry "entry.edn")]
                     (when (fs/exists? f)
                       (:case (edn/read-string (slurp (str f))))))))
           set))))

(defn -main
  [& _args]
  (u/require-timeout!)
  (let [root (u/repo-root)
        {:keys [cases errors]} (case*/load-all root)
        errors (atom (vec errors))
        versions (distinct (mapcat :versions cases))]
    (when (empty? cases)
      (swap! errors conj "bench/scenarios: no cases found"))
    (let [tmp (u/temp-dir "bench-resolve.")]
      (doseq [v versions
              :when (string? v)]
        (print "bench:check: resolving org.clojure/clojure" v "…") (flush)
        (let [r (resolve-version tmp v)]
          (if (zero? (:exit r))
            (println " ok")
            (do (println " FAILED")
                (swap! errors conj (str "version " (pr-str v) " does not resolve: "
                                        (str/trim (str (:err r)))))))))
      (doseq [c cases
              v (case*/versions-of c)]
        (check-case-version c v errors tmp))
      (fs/delete-tree tmp))
    (let [golden (golden-run-cases root)]
      (doseq [c cases]
        (when (and (nil? (:behavior c)) (not (contains? golden (:name c))))
          (swap! errors conj (str (:label c)
                                  ": no :behavior and no golden run in bench/canned")))))
    (check-coverage root errors)
    (if (seq @errors)
      (do (doseq [e (distinct @errors)]
            (println "bench:check:" e))
          (System/exit 1))
      (do (println "bench:check:" (count cases) "case(s),"
                   (count versions) "version(s) resolved,"
                   "solutions scored, coverage table enforced")
          (System/exit 0)))))
