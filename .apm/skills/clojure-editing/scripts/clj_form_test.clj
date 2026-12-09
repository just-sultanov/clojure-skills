(ns clj-form-test
  (:require [babashka.fs :as fs]
            [clj-form :as f]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [rewrite-clj.node :as n])
  (:import (java.nio ByteBuffer)
           (java.nio.file LinkOption)
           (java.nio.file.attribute UserDefinedFileAttributeView)))

(defn index-of [text]
  (let [doc (f/parse-all text)]
    {:doc doc :index (f/build-index doc)}))

(defn candidates-for [text address include-uneval?]
  (let [{:keys [index]} (index-of text)
        node (f/address-form address)]
    (filterv #(f/matches? (:node %) node) (f/candidates index include-uneval?))))

(defn entry-for [text address]
  (first (candidates-for text address false)))

(defn apply-span [text span]
  (str (subs text 0 (:start span)) (:text span) (subs text (:end span))))

(defn remove-with-span [text address]
  (let [{:keys [doc index]} (index-of text)
        entry (entry-for text address)]
    (apply-span text (f/removal-span text doc index entry))))

(defn binding-vector-of [text]
  (let [{:keys [index]} (index-of text)]
    (some #(when (= :vector (f/tag (:node %))) %) (:entries index))))

(deftest matcher
  (testing "written forms compare structurally"
    (is (f/matches? (f/address-form "^:private foo") (f/address-form "^:private foo")))
    (is (not (f/matches? (f/address-form "^:private foo") (f/address-form "^:public foo"))))
    (is (f/matches? (f/address-form "#(foo %)") (f/address-form "#(foo %)")))
    (is (not (f/matches? (f/address-form "#(foo %)") (f/address-form "(foo %)"))))
    (is (f/matches? (f/address-form "#=(+ 1 2)") (f/address-form "#=(+ 1 2)")))
    (is (f/matches? (f/address-form "~@x") (f/address-form "~@x"))))
  (testing "the table's consequences"
    (is (not (f/matches? (f/address-form "'x") (f/address-form "(quote x)"))))
    (is (not (f/matches? (f/address-form "1") (f/address-form "01"))))
    (is (not (f/matches? (f/address-form "{:a 1 :b 2}") (f/address-form "{:b 2 :a 1}"))))
    (is (not (f/matches? (f/address-form "#:a{:b 1}") (f/address-form "{:a/b 1}"))))))

(deftest uneval-visibility
  (let [text "(defn f []\n  #_(foo 1))\n"]
    (is (empty? (candidates-for text "(foo 1)" false)))
    (is (= 1 (count (candidates-for text "(foo 1)" true))))))

(deftest placeholder-scan
  (is (= "x P0 y P z" (f/expand-placeholders "x %%0 y %% z" "Z" "P")))
  (is (= "Z" (f/expand-placeholders "%0" "Z" "P")))
  (is (= "%1 %&" (f/expand-placeholders "%1 %&" "Z" "P"))))

(deftest placeholder-expansion
  (let [expanded (f/expand-payload "(retry 3 %0)" "(foo 1)")]
    (is (:has-placeholder? expanded))
    (is (:live? expanded))
    (is (= ["(retry 3 (foo 1))"] (mapv f/preview (:forms expanded)))))
  (is (not (:live? (f/expand-payload "\"%0\"" "(foo 1)"))))
  (is (not (:live? (f/expand-payload "(bar 2) ; %0" "(foo 1)"))))
  (is (not (:live? (f/expand-payload "#_%0 (bar 2)" "(foo 1)"))))
  (is (= "(bar %)" (f/preview (first (:forms (f/expand-payload "(bar %%)" "(foo)")))))))

(deftest percent-placeholder
  (testing "a %% inside a dead leaf is restored verbatim"
    (is (= "(format \"%d%%\" n)"
           (f/preview (first (:forms (f/expand-payload "(format \"%d%%\" n)" "(foo)"))))))
    (is (= "(prn #\"%%\")"
           (f/preview (first (:forms (f/expand-payload "(prn #\"%%\")" "(foo)"))))))
    (is (= "(bar 2) ; %%" (:text (f/expand-payload "(bar 2) ; %%" "(foo)"))))
    (is (= "#_%% (bar 2)" (:text (f/expand-payload "#_%% (bar 2)" "(foo)")))))
  (testing "%%0 and a repeated %0 are literal"
    (is (= "(bar %0)" (f/preview (first (:forms (f/expand-payload "(bar %%0)" "(foo)"))))))
    (let [expanded (f/expand-payload "(foo \"a%0b%0\")" "(bar)")]
      (is (= "(foo \"a%0b%0\")" (:text expanded)))
      (is (:has-placeholder? expanded))
      (is (not (:live? expanded))))))

(deftest dropped-counts
  (is (= {:comments 1 :unevals 0 :first [2 8]}
         (f/count-dropped "(defn f []\n  (foo ; c\n   1))\n" 0 40)))
  (is (= 1 (:unevals (f/count-dropped "(defn f [] #_x)" 0 18))))
  (is (zero? (f/total-dropped (f/count-dropped "(defn f [] 1)" 0 14)))))

(deftest dropped-counts-multiline
  (let [text "(defn f []\n  ; note\n  (foo #_bar 1))\n"]
    (is (= {:comments 1 :unevals 1 :first [2 3]}
           (f/count-dropped text 0 (count text))))))

(deftest removal-unit
  (testing "middle, last and first children"
    (is (= "(defn f []\n  (a 1)\n  (c 3))\n"
           (remove-with-span "(defn f []\n  (a 1)\n  (b 2)\n  (c 3))\n" "(b 2)")))
    (is (= "(defn f []\n  (a 1)\n  (b 2))\n"
           (remove-with-span "(defn f []\n  (a 1)\n  (b 2)\n  (c 3))\n" "(c 3)")))
    (is (= "(defn f []\n  (b 2))\n"
           (remove-with-span "(defn f []\n  (a 1)\n  (b 2))\n" "(a 1)"))))
  (testing "a pair goes with its key and value"
    (is (= "{:a 1\n :c 3}\n"
           (remove-with-span "{:a 1\n :b 2\n :c 3}\n" ":b"))))
  (testing "top level keeps one blank line and the final newline"
    (is (= "(defn a [] 1)\n\n(defn c [] 3)\n"
           (remove-with-span "(defn a [] 1)\n\n(defn b [] 2)\n\n(defn c [] 3)\n"
                             "(defn b [] 2)")))
    (is (= "(defn a [] 1)\n\n(defn b [] 2)\n"
           (remove-with-span "(defn a [] 1)\n\n(defn b [] 2)\n\n(defn c [] 3)\n"
                             "(defn c [] 3)"))))
  (testing "the only form leaves 0 bytes"
    (is (= "" (remove-with-span "(defn only [] 1)\n" "(defn only [] 1)")))))

(deftest indentation
  (is (= 2 (f/indent-column (f/address-form "(foo\n  bar)"))))
  (is (= 3 (f/indent-column (f/address-form "(\n  foo)"))))
  (is (= " " (f/indent-string (f/address-form "(foo\n  bar)")))))

(deftest pair-detection
  (let [let-text "(let [a 1] a)"
        vector (binding-vector-of let-text)
        {:keys [index]} (index-of let-text)
        entry (f/entry-by-node index (:node vector))]
    (is (some? entry))
    (is (= :vector (f/tag (:node entry))))
    (is (true? (f/pair-collection? (:node vector) index))))
  (doseq [text ["(fn [a] a)" "(for [a xs] a)" "(letfn [(f [] 1)] 1)"]]
    (let [vector (binding-vector-of text)]
      (is (false? (let [{:keys [index]} (index-of text)]
                    (f/pair-collection? (:node vector) index)))
          text))))

(deftest parity
  (let [violations (fn [text]
                     (let [{:keys [index]} (index-of text)]
                       (f/parity-violations index)))]
    (is (= 1 (count (violations "(let [a 1 b] a)"))))
    (is (empty? (violations "(let [a 1 #?@(:clj [b])] a)")))
    (is (= 1 (count (violations "(let [a 1 #?(:clj b)] a)"))))
    (is (empty? (violations "{:a 1 :b 2}")))))

(deftest diff-ops-test
  (is (= [[:equal "a"] [:delete "b"] [:insert "x"] [:equal "c"]]
         (f/diff-ops ["a" "b" "c"] ["a" "x" "c"])))
  (testing "the cell cap turns the middle into delete plus insert"
    (let [old (mapv #(str "old " %) (range 600))
          new (mapv #(str "new " %) (range 600))
          ops (f/diff-ops old new)]
      (is (= 1200 (count ops)))
      (is (every? #(= :delete (first %)) (take 600 ops)))
      (is (every? #(= :insert (first %)) (drop 600 ops)))))
  (testing "unified diff keeps context and adds a hunk header"
    (let [diff (f/unified-diff "a.clj" "a\nb\nc\n" "a\nx\nc\n")]
      (is (= "--- a/a.clj" (first diff)))
      (is (= "+++ b/a.clj" (second diff)))
      (is (str/starts-with? (nth diff 2) "@@ -1,3 +1,3 @@")))))

(deftest encoding
  (is (= :lf (f/eol-kind "a\nb\n")))
  (is (= :crlf (f/eol-kind "a\r\nb\r\n")))
  (is (= :mixed (f/eol-kind "a\nb\r\n")))
  (is (= "(defn f [] 1)\n" (f/settle-final-newline "(defn f [] 1)" true)))
  (is (= "(defn f [] 1)" (f/settle-final-newline "(defn f [] 1)\n" false)))
  (is (= "" (f/settle-final-newline "" true))))

(deftest eol-normalization
  (is (= "a\nb\n" (f/normalize-eol "a\r\nb\n" :keep-majority)))
  (is (= "a\r\nb\r\nc\r\n" (f/normalize-eol "a\r\nb\r\nc\n" :keep-majority)))
  (is (= "a\r\nb\r\nc\r\n" (f/normalize-eol "a\r\nb\r\nc\r" :keep-majority)))
  (is (= "a\nb\nc\n" (f/normalize-eol "a\r\nb\nc\r" :normalize))))

(deftest feature-selection
  (let [text "#?(:clj (defn f [] 1)\n   :cljs (defn f [] 2))\n"
        selected (f/select-feature (f/parse-all text) :clj)
        candidates (f/var-candidates selected)]
    (is (= ["f"] (mapv :name candidates)))
    (is (= "(defn f [] 1)" (n/string (:node (first candidates)))))
    (is (= 1 (:row (meta (:node (first candidates)))))))
  (let [text "#?(:cljs (defn g [] 1)\n   :default (defn g [] 2))\n"
        selected (f/select-feature (f/parse-all text) :clj)
        candidates (f/var-candidates selected)]
    (is (= ["g"] (mapv :name candidates)))
    (is (= "(defn g [] 2)" (n/string (:node (first candidates)))))))

(deftest var-candidates-include-uneval
  (let [text "(defn live [] 1)\n\n#_(defn dead [] 2)\n"
        doc (f/parse-all text)]
    (is (= ["live"] (mapv :name (f/var-candidates doc))))
    (is (= ["live" "dead"] (mapv :name (f/var-candidates doc true)))))
  (testing "a #_ in a top-level #? branch and a nested #_ are scopes"
    (is (= ["dead"]
           (mapv :name (f/var-candidates
                        (f/parse-all "#?(:clj #_(defn dead [] 1))\n") true))))
    (is (= ["live" "g"]
           (mapv :name (f/var-candidates
                        (f/parse-all "(defn live [] 0)\n#_#?(:clj (defn g [] 1))\n")
                        true))))))

(deftest duplicate-var-hint
  (let [hint (fn [text]
               (let [{:keys [doc index]} (index-of text)]
                 (f/duplicate-var-hint
                  index
                  (filterv #(= "f" (:name %)) (f/var-candidates doc)))))]
    (is (= "pass --feature to pick a reader-conditional branch"
           (hint "#?(:clj (defn f [] 1)\n   :cljs (defn f [] 2))\n")))
    (is (= "pass --line 1 to pick one"
           (hint "(defn f [] 1)\n\n(defn f [] 2)\n")))
    (is (= "pass --at with one of these forms"
           (hint "(defn f [] 1) (defn f [] 2)\n")))
    (is (= "pass --line 1 to pick one"
           (hint "(defn f [] 1)\n\n#?(:clj (defn f [] 2))\n")))))

(deftest atomic-write
  (let [dir (fs/create-temp-dir)]
    (try
      (let [file (fs/file dir "a.clj")
            link (fs/file dir "link.clj")
            target (fs/file dir "target.clj")]
        (spit file "(defn f [] 1)\n")
        (fs/set-posix-file-permissions file "rw-r-----")
        (f/write-atomic! (str file) "(defn f [] 2)\n")
        (is (= "(defn f [] 2)\n" (slurp file)))
        (is (= "rw-r-----" (fs/posix->str (fs/posix-file-permissions file))))
        (is (empty? (fs/glob dir ".clj-form-*")))
        (spit target "(defn f [] 1)\n")
        (fs/create-sym-link link target)
        (f/write-atomic! (str link) "(defn f [] 3)\n")
        (is (fs/sym-link? link))
        (is (= "(defn f [] 3)\n" (slurp target))))
      (finally
        (fs/delete-tree dir)))))

(deftest extended-attributes
  (let [dir (fs/create-temp-dir)]
    (try
      (let [with-xattr (fs/file dir "with.clj")
            plain (fs/file dir "plain.clj")]
        (spit with-xattr "(defn f [] 1)\n")
        (spit plain "(defn f [] 1)\n")
        (when-let [view (java.nio.file.Files/getFileAttributeView
                         (fs/path with-xattr) UserDefinedFileAttributeView
                         (make-array LinkOption 0))]
          (try
            (.write view "test" (ByteBuffer/wrap (.getBytes "hello" "UTF-8")))
            (catch UnsupportedOperationException _ nil)
            (catch java.io.IOException _ nil)))
        (when (f/extended-attributes? (str with-xattr))
          (is (true? (f/extended-attributes? (str with-xattr))))
          (let [err (java.io.StringWriter.)]
            (binding [*err* err]
              (f/write-atomic! (str with-xattr) "(defn f [] 2)\n"))
            (is (= 1 (count (re-seq #"extended attributes were not copied"
                                    (str err)))))))
        (is (false? (f/extended-attributes? (str plain))))
        (let [err (java.io.StringWriter.)]
          (binding [*err* err]
            (f/write-atomic! (str plain) "(defn f [] 3)\n"))
          (is (empty? (str err)))))
      (finally
        (fs/delete-tree dir)))))

(deftest version-matches-manifest
  ;; Installed skills have no apm.yml next to the script; skipping outside the
  ;; repository is intentional.
  (let [manifest (fs/file (fs/cwd) "apm.yml")]
    (when (fs/exists? manifest)
      (is (= f/VERSION
             (second (re-find #"(?m)^version:\s*(\S+)" (slurp manifest))))))))

(deftest in-level-kind
  (is (f/name-value? "handler"))
  (is (f/name-value? "*foo*"))
  (is (not (f/name-value? "123")))
  (is (not (f/name-value? "'(foo)"))))

(deftest line-wrapper
  (let [text "(defn h []\n  'quoted)\n"
        {:keys [index]} (index-of text)]
    (is (= :quote (f/tag (:node (f/resolve-line index 2 false)))))))

(deftest placeholder-tokens-test
  (is (= ["%0"] (f/placeholder-tokens (f/forms-in "(foo %0)"))))
  (is (= ["%%"] (f/placeholder-tokens (f/forms-in "%%"))))
  (is (empty? (f/placeholder-tokens (f/forms-in "(prn \"100%% done\")"))))
  (is (empty? (f/placeholder-tokens (f/forms-in "(bar 2) ; %0"))))
  (is (empty? (f/placeholder-tokens (f/forms-in "#_%0 (bar 2)"))))
  (is (empty? (f/placeholder-tokens (f/forms-in "#\"%0\" x")))))

(deftest payload-dropped-test
  (let [counts (fn [text] ((juxt :comments :unevals) (f/payload-dropped text)))]
    (is (= [0 0] (counts "(a ; keep\n 1)")))
    (is (= [1 0] (counts "(a) ; trailing")))
    (is (= [0 1] (counts "#_(a) (b)")))
    (is (= [1 1] (counts "(a) #_(c) ; d")))
    (is (= [0 0] (counts "(a) (b)")))))

(deftest new-violations-test
  (let [before [{:row 2 :col 8}]
        shift [{:row 3 :col 8}]]
    (is (empty? (f/new-violations [] [])))
    (is (empty? (f/new-violations before before)))
    (is (= shift (f/new-violations [] shift)))
    (is (= shift (f/new-violations before shift)))
    (is (= 2 (count (f/new-violations before (conj shift {:row 5 :col 2})))))))

(deftest shift-violations-test
  (testing "an insertion moves later positions by the payload length"
    (let [text "aa\nbb\ncc\n"
          edited "aa\nX\nbb\ncc\n"
          span {:start 3 :end 3 :text "X\n"}]
      (is (= [{:row 3 :col 1} {:row 4 :col 1}]
             (f/shift-violations [{:row 2 :col 1} {:row 3 :col 1}]
                                 text span edited)))))
  (testing "a replacement keeps the start and drops positions inside it"
    (let [text "aa\nbb\n"
          edited "aa\ncc\n"
          span {:start 3 :end 6 :text "cc\n"}]
      (is (= [{:row 2 :col 1}]
             (f/shift-violations [{:row 2 :col 1} {:row 2 :col 2}]
                                 text span edited))))))
