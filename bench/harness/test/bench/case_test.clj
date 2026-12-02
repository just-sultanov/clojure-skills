(ns bench.case-test
  (:require [babashka.fs :as fs]
            [bench.case :as case*]
            [clojure.edn :as edn]
            [clojure.test :refer [deftest is]]))

(defn- make-root []
  (let [root (str (fs/create-temp-dir {:prefix "bench-case."}))]
    (fs/create-dirs (fs/path root ".apm" "skills" "clojure-versions"))
    (spit (str (fs/path root ".apm" "skills" "clojure-versions" "SKILL.md"))
          "---\nname: clojure-versions\ndescription: probe\n---\n")
    root))

(defn- make-case
  [root edn-body]
  (let [dir (fs/path root "bench" "scenarios" "clojure-versions" "probe")]
    (fs/create-dirs (fs/path dir "fixture" "src"))
    (fs/create-dirs (fs/path dir "fixture" "solution" "src"))
    (fs/create-dirs (fs/path dir "fixture" "solution-1.12" "src"))
    (spit (str (fs/path dir "case.edn")) edn-body)
    (spit (str (fs/path dir "readme.md")) "probe readme\n")
    (spit (str (fs/path dir "fixture" "deps.edn")) "{{version}}")
    (spit (str (fs/path dir "fixture" "src" "a.clj")) "(ns a)\n(stub)\n")
    (spit (str (fs/path dir "fixture" "solution" "src" "a.clj")) "(ns a)\n(base)\n")
    (spit (str (fs/path dir "fixture" "solution-1.12" "src" "a.clj"))
          "(ns a)\n(per-1.12)\n{{version}}\n")
    (str dir)))

(def valid-edn
  (pr-str {:skill "clojure-versions"
           :claim "probe claim"
           :reading "probe reading"
           :prompt "do the thing"
           :versions ["1.12" "1.13.0-alpha11"]
           :conditions [{:name "noskill" :skills []}
                        {:name "skill" :skills ["clojure-versions"]}]
           :runs 2
           :temperature 1.0
           :timeout 60
           :behavior [["sh" "-c" "exit 1"]]
           :code {:use {":keys!\\s" {:min-version "1.13"}}}
           :answer {:any ["1\\.13"]}
           :files ["deps.edn"]}))

(deftest materialize-excludes-solutions-and-substitutes
  (let [root (make-root)
        dir (make-case root valid-edn)
        c {:dir dir}
        dest (fs/path root "run")]
    (case*/materialize c "1.12" dest)
    (is (not (fs/exists? (fs/path dest "solution"))))
    (is (not (fs/exists? (fs/path dest "solution-1.12"))))
    (is (not (case*/contains-solution? dest)))
    (is (= "1.12" (slurp (str (fs/path dest "deps.edn")))))
    (is (= "(ns a)\n(stub)\n" (slurp (str (fs/path dest "src" "a.clj")))))))

(deftest materialize-solution-merges-per-version-overlay-on-top
  (let [root (make-root)
        dir (make-case root valid-edn)
        c {:dir dir}
        dest (fs/path root "sol")]
    (case*/materialize-solution c "1.12" dest)
    (is (= "(ns a)\n(per-1.12)\n1.12\n" (slurp (str (fs/path dest "src" "a.clj")))))
    (case*/materialize-solution c "1.13.0-alpha11" (fs/path root "sol2"))
    (is (= "(ns a)\n(base)\n" (slurp (str (fs/path root "sol2" "src" "a.clj")))))))

(deftest load-all-validates
  (let [root (make-root)
        _ (make-case root valid-edn)
        {:keys [cases errors]} (case*/load-all root)]
    (is (empty? errors))
    (is (= 1 (count cases)))
    (is (= "sampling" (case*/mode-of (first cases))))
    (is (= "/skill:x do the thing"
           (case*/prompt-for (first cases) {:prompt-prefix "/skill:x "})))))

(deftest load-all-can-select-cases-by-name
  (let [root (make-root)
        dir (make-case root valid-edn)
        other (fs/path root "bench" "scenarios" "clojure-versions" "probe-two")]
    (fs/copy-tree dir other)
    (let [all (:cases (case*/load-all root))
          picked (:cases (case*/load-all root :cases #{"probe-two"}))]
      (is (= 2 (count all)))
      (is (= ["probe-two"] (map :name picked)))
      (is (= 1 (count picked))))))

(deftest load-all-rejects-a-case-without-a-control-arm
  (let [root (make-root)
        _ (make-case root (pr-str {:skill "clojure-versions"
                                   :claim "c" :prompt "p"
                                   :conditions [{:name "skill" :skills ["clojure-versions"]}]}))
        {:keys [errors]} (case*/load-all root)]
    (is (some #(re-find #"no control condition" %) errors))))

(deftest load-all-rejects-a-case-whose-skill-is-not-its-directory
  (let [root (make-root)
        _ (fs/create-dirs (fs/path root ".apm" "skills" "clojure-style"))
        _ (spit (str (fs/path root ".apm" "skills" "clojure-style" "SKILL.md"))
                "---\nname: clojure-style\ndescription: probe\n---\n")
        _ (make-case root (pr-str {:skill "clojure-style"
                                   :claim "c" :prompt "p"
                                   :conditions [{:name "noskill" :skills []}]}))
        {:keys [errors]} (case*/load-all root)]
    (is (some #(re-find #"must match its directory" %) errors))))

(deftest load-all-rejects-an-unknown-skill-and-a-bad-regex
  (let [root (make-root)
        _ (make-case root (pr-str {:skill "nope" :claim "c" :prompt "p"
                                   :conditions [{:name "noskill" :skills []}]
                                   :code {:avoid ["[unclosed"]}}))
        {:keys [errors]} (case*/load-all root)]
    (is (some #(re-find #"not a directory under" %) errors))
    (is (some #(re-find #"regex does not compile" %) errors))))

(deftest load-all-rejects-duplicate-versions
  (let [root (make-root)
        _ (make-case root (pr-str (assoc (edn/read-string valid-edn)
                                         :versions ["1.12" "1.12"])))
        {:keys [errors]} (case*/load-all root)]
    (is (some #(re-find #"not unique" %) errors)
        "two entries would share one run directory")))

(deftest load-all-rejects-a-non-string-reading
  (let [root (make-root)
        _ (make-case root (pr-str (assoc (edn/read-string valid-edn)
                                         :reading 42)))
        {:keys [errors]} (case*/load-all root)]
    (is (some #(re-find #":reading must be a non-empty string" %) errors))))

(deftest load-all-rejects-a-case-without-reading
  (let [root (make-root)
        _ (make-case root (pr-str (dissoc (edn/read-string valid-edn) :reading)))
        {:keys [errors]} (case*/load-all root)]
    (is (some #(re-find #":reading must be a non-empty string" %) errors)
        "every case names what a pass needs")))
