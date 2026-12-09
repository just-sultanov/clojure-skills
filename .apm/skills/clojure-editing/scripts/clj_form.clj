(ns clj-form
  "Structural editing of one Clojure file.

  Every command addresses one form as text and owns brackets, layout and
  validity. Invoke as `bb clj-form.clj <command> ...`. Loading this namespace
  does not run -main: the last form checks *file*."
  (:require [babashka.cli :as cli]
            [babashka.fs :as fs]
            [babashka.process :as process]
            [cheshire.core :as json]
            [clojure.string :as str]
            [rewrite-clj.node :as n]
            [rewrite-clj.parser :as p])
  (:import (java.io IOException)
           (java.nio ByteBuffer)
           (java.nio.charset CharacterCodingException Charset CodingErrorAction)
           (java.nio.file CopyOption Files LinkOption StandardCopyOption)
           (java.nio.file.attribute BasicFileAttributes)))

;; Keep in sync with apm.yml; `mise run release` bumps both.
(def VERSION "0.13.3")

(def ^:private opaque-tags #{:whitespace :newline :comma})
(def ^:private non-form-tags #{:whitespace :newline :comma :comment :uneval})
(def ^:private bracket-tags #{:list :vector :set :map})
(def ^:private wrapper-tags #{:quote :syntax-quote :unquote :unquote-splicing
                              :deref :var :eval})
(def ^:private line-tags
  #{:token :regex :list :vector :set :map :namespaced-map :reader-macro :fn
    :meta :quote :syntax-quote :unquote :unquote-splicing :deref :var :eval})
(def ^:private var-heads
  #{"def" "defn" "defn-" "defmacro" "defmulti" "defonce" "defprotocol"
    "deftype" "defrecord" "definterface" "definline" "deftest"})
(def ^:private binding-heads
  #{"let" "loop" "when-let" "if-let" "when-some" "if-some" "with-open"
    "binding" "with-redefs" "with-local-vars"})
;; No digits: a leading digit cannot start a symbol, so a numeric --in level
;; is an address, not a name.
(def ^:private symbol-start
  (set (concat (map str "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ")
               (map str "_*+!-<>=?$%&."))))

;; ---------------------------------------------------------------------------
;; Output

(defn warn! [message]
  (binding [*out* *err*] (println (str "clj-form: warning: " message))))

(declare fail usage! take-value require-address preview suffix)

;; ---------------------------------------------------------------------------
;; Text offsets

(defn line-starts [text]
  (loop [i 0 starts [0]]
    (if-let [j (str/index-of text "\n" i)]
      (recur (inc j) (conj starts (inc j)))
      starts)))

(defn pos->offset
  ([text row col] (pos->offset (line-starts text) text row col))
  ([starts text row col]
   (+ (get starts (dec row) (count text)) (dec col))))

(defn node-start
  ([text node] (node-start (line-starts text) text node))
  ([starts text node]
   (pos->offset starts text (:row (meta node)) (:col (meta node)))))

(defn node-end
  ([text node] (node-end (line-starts text) text node))
  ([starts text node]
   (pos->offset starts text (:end-row (meta node)) (:end-col (meta node)))))

(defn node-span [starts text node]
  {:start (node-start starts text node)
   :end (node-end starts text node)})

(defn line-start-of [text pos]
  (inc (or (str/last-index-of text "\n" (max 0 (dec pos))) -1)))

(defn line-end-of [text pos]
  (or (str/index-of text "\n" pos) (count text)))

(def ^:private whitespace-chars #{\space \tab \newline \return \,})

(defn skip-ws-forward [text pos]
  (loop [i pos]
    (if (and (< i (count text)) (contains? whitespace-chars (.charAt text i)))
      (recur (inc i))
      i)))

(defn skip-ws-backward [text pos]
  (loop [i pos]
    (if (and (pos? i) (contains? whitespace-chars (.charAt text (dec i))))
      (recur (dec i))
      i)))

(defn trailing-comment-end [text pos]
  (let [match (re-find #"^[ \t,]*;" (subs text pos))]
    (when match
      (let [semicolon (+ pos (dec (count match)))
            nl (str/index-of text "\n" semicolon)]
        (or nl (count text))))))

(defn comment-line? [text start end]
  (let [line (str/trim (subs text start end))]
    (and (str/starts-with? line ";") (not= ";" line))))

(defn attached-comment-start [text pos]
  (let [line-start (line-start-of text pos)]
    (if-not (str/blank? (subs text line-start pos))
      pos
      (loop [start line-start]
        (if (zero? start)
          start
          (let [prev-end (dec start)
                prev-start (line-start-of text prev-end)]
            (if (comment-line? text prev-start prev-end)
              (recur prev-start)
              start)))))))

;; ---------------------------------------------------------------------------
;; Nodes

(defn tag [node] (n/tag node))

(defn opaque? [node] (contains? opaque-tags (tag node)))

(defn comment? [node] (= :comment (tag node)))

(defn uneval? [node] (= :uneval (tag node)))

(defn form? [node] (not (contains? non-form-tags (tag node))))

(defn significant [nodes] (filterv form? nodes))

(defn child-nodes [node]
  (if (n/inner? node) (n/children node) []))

(defn node-key [node]
  (when-let [row (:row (meta node))]
    [row (:col (meta node))]))

(defn meta-parts [node]
  (let [children (remove opaque? (n/children node))]
    {:meta (first children) :target (last children)}))

(defn target-node [node]
  (last (remove opaque? (n/children node))))

(defn namespaced-map-parts [node]
  (let [children (remove opaque? (n/children node))]
    {:qualifier (first children) :map (last children)}))

(defn reader-tag [node]
  (when-let [token (first (n/children node))]
    (str/trim (n/string token))))

(defn conditional? [node]
  (and (= :reader-macro (tag node)) (= "?" (reader-tag node))))

(defn conditional-splicing? [node]
  (and (= :reader-macro (tag node)) (= "?@" (reader-tag node))))

(defn feature-key [node]
  (let [text (n/string node)]
    (when (str/starts-with? text ":")
      (keyword (subs text 1)))))

(defn select-feature
  "Keep the branch of each reader conditional that matches feature, or the
  :default branch when no branch matches. Node metadata still points at the
  original text, so spans stay valid."
  [node feature]
  (if (or (conditional? node) (conditional-splicing? node))
    (let [children (n/children node)
          list-node (some #(when (contains? bracket-tags (tag %)) %) children)
          pairs (when list-node
                  (partition 2 (significant (n/children list-node))))
          chosen (or (some (fn [[branch-key form]]
                             (when (= feature (feature-key branch-key))
                               [branch-key form]))
                           pairs)
                     (some (fn [[branch-key form]]
                             (when (= :default (feature-key branch-key))
                               [branch-key form]))
                           pairs))
          new-list (when chosen
                     (n/replace-children list-node (vec chosen)))]
      (if new-list
        (n/replace-children node
                            (map #(if (identical? % list-node) new-list %) children))
        node))
    (if (n/inner? node)
      (n/replace-children node (map #(select-feature % feature) (n/children node)))
      node)))

(defn collection? [node] (contains? bracket-tags (tag node)))

(defn collection-entry? [node]
  (or (collection? node) (= :fn (tag node))))

(defn inner-bounds [text node]
  (let [start (node-start text node)
        shift (if (= :set (tag node)) 2 1)]
    {:start (+ start shift)
     :end (+ start (count (n/string node)) -1)}))

(defn first-content-child [node]
  (first (remove opaque? (n/children node))))

(defn indent-column [node]
  (let [child (first-content-child node)
        row (:row (meta node))
        col (:col (meta node))]
    (if (and child (= row (:row (meta child))))
      (:col (meta child))
      (+ (or col 1) 2))))

(defn indent-string [node]
  (str/join "" (repeat (dec (indent-column node)) " ")))

(defn single-line? [node]
  (= (:row (meta node)) (:end-row (meta node))))

(defn empty-collection? [node]
  (not-any? #(not (contains? opaque-tags (tag %))) (n/children node)))

;; ---------------------------------------------------------------------------
;; Matching

(declare shape)

(defn shape-children [node]
  (mapv shape (significant (n/children node))))

(defn shape [node]
  (let [t (tag node)]
    (cond
      (contains? opaque-tags t) nil
      (= :comment t) [:comment (n/string node)]
      (= :namespaced-map t)
      (let [{:keys [qualifier] map-node :map} (namespaced-map-parts node)]
        [:namespaced-map (n/string qualifier) (shape map-node)])
      (= :meta t)
      (let [{meta-node :meta target :target} (meta-parts node)]
        [:meta (shape meta-node) (shape target)])
      (contains? wrapper-tags t) [t (shape (target-node node))]
      (= :reader-macro t)
      [:reader-macro (reader-tag node) (mapv shape (significant (rest (n/children node))))]
      (= :fn t) [:fn (shape-children node)]
      (= :regex t) [:regex (n/string node)]
      (= :token t) [:token (n/string node)]
      (contains? bracket-tags t) [t (shape-children node)]
      :else [t (n/string node)])))

(defn matches? [node address] (= (shape node) (shape address)))

(defn form-children
  "Children of node for the index walk; uneval is walked so --include-uneval
  can reach its content, and a reader macro's tag token is skipped."
  [node]
  (let [t (tag node)]
    (cond
      (= :uneval t) (child-nodes node)
      (contains? non-form-tags t) []
      (= :namespaced-map t) [(:map (namespaced-map-parts node))]
      (= :meta t) [(:target (meta-parts node))]
      (contains? wrapper-tags t) [(target-node node)]
      (= :reader-macro t) (rest (child-nodes node))
      :else (child-nodes node))))

;; ---------------------------------------------------------------------------
;; Document index

(defn build-index
  "Index every node by position. Entries inside #_ carry :dead true."
  [doc]
  (let [entries (atom [])
        by-key (atom {})]
    (letfn [(walk [node parent depth dead]
              (when-not (contains? #{:whitespace :newline :comma} (tag node))
                (let [entry {:node node :parent parent :depth depth :dead dead}
                      node-key-value (node-key node)]
                  (swap! entries conj entry)
                  (when node-key-value (swap! by-key assoc node-key-value entry))
                  (let [children (form-children node)
                        dead' (or dead (= :uneval (tag node)))]
                    (doseq [child children]
                      (walk child entry (inc depth) dead'))))))]
      (walk doc nil 0 false)
      {:entries @entries :by-key @by-key})))

(defn candidate? [entry include-uneval]
  (let [node (:node entry)]
    (and (not (contains? #{:comment :uneval :map-qualifier} (tag node)))
         (or include-uneval (not (:dead entry))))))

(defn entry-by-node [index node]
  (when-let [node-key-value (node-key node)]
    (get (:by-key index) node-key-value)))

(defn candidates [index include-uneval]
  (filterv #(candidate? % include-uneval) (:entries index)))

(defn ancestor? [maybe-ancestor entry]
  (loop [e (:parent entry)]
    (cond
      (nil? e) false
      (identical? e maybe-ancestor) true
      :else (recur (:parent e)))))

(defn subtree-candidates [index root include-uneval]
  (filterv (fn [entry]
             (and (candidate? entry include-uneval)
                  (not (identical? entry root))
                  (ancestor? root entry)))
           (:entries index)))

(defn branch-forms
  "Branch forms of a reader conditional, or nil when it has no bracket list.
  A #_ branch is kept: --include-uneval may want what it discards."
  [node]
  (when (conditional? node)
    (when-let [list-node (some #(when (contains? bracket-tags (tag %)) %) (n/children node))]
      (vec (take-nth 2
                     (rest (remove #(contains? #{:whitespace :newline :comma :comment}
                                               (tag %))
                                   (n/children list-node))))))))

(defn top-level-scopes
  "Top-level forms plus the branch forms of a top-level #?. With
  include-uneval, a top-level #_ contributes the forms it discards, so --in
  names reach inside it; the walk continues through nested #_ and #?."
  ([doc] (top-level-scopes doc false))
  ([doc include-uneval]
   (letfn [(expand [node]
             (cond
               (contains? #{:whitespace :newline :comma :comment} (tag node)) []
               (uneval? node) (if include-uneval
                                (mapcat expand (significant (child-nodes node)))
                                [])
               (conditional? node) (let [branches (branch-forms node)]
                                     (if (seq branches)
                                       (mapcat expand branches)
                                       [node]))
               :else [node]))]
     (vec (mapcat expand (n/children doc))))))

(defn var-form [node]
  (let [unwrapped (if (= :meta (tag node)) (:target (meta-parts node)) node)]
    (when (= :list (tag unwrapped))
      (let [children (significant (n/children unwrapped))
            head (first children)
            name-node (second children)]
        (when (and head (= :token (tag head)))
          (let [var-name (when name-node
                           (if (= :meta (tag name-node))
                             (:target (meta-parts name-node))
                             name-node))]
            (when (and (contains? var-heads (n/string head))
                       var-name (= :token (tag var-name)))
              {:node node :name (n/string var-name)})))))))

(defn ns-form? [node]
  (let [unwrapped (if (= :meta (tag node)) (:target (meta-parts node)) node)]
    (and (= :list (tag unwrapped))
         (let [head (first (significant (n/children unwrapped)))]
           (and head (= :token (tag head)) (= "ns" (n/string head)))))))

(defn var-candidates
  "Top-level vars, plus those inside a #_ in a top-level scope when
  include-uneval. --var calls the arity-1 form, so it stays a no-op with the
  flag."
  ([doc] (var-candidates doc false))
  ([doc include-uneval]
   (reduce (fn [acc node]
             (cond
               (ns-form? node) (conj acc {:node node :name "ns"})
               (var-form node) (conj acc (var-form node))
               :else acc))
           []
           (top-level-scopes doc include-uneval))))

;; ---------------------------------------------------------------------------
;; Parsing

(defn parse-all [text] (p/parse-string-all text))

(defn parse-in [text]
  (try (parse-all text)
       (catch clojure.lang.ExceptionInfo e
         {:error {:message (or (:msg (ex-data e)) (ex-message e))
                  :row (:row (ex-data e)) :col (:col (ex-data e))}})))

(defn forms-in [text]
  (vec (significant (n/children (parse-all text)))))

(defn address-form [value]
  (when (str/blank? (or value ""))
    (throw (ex-info "empty address; pass a form with --at" {:exit 3})))
  (let [forms (try (forms-in value)
                   (catch clojure.lang.ExceptionInfo e
                     (throw (ex-info (str "cannot parse the address: "
                                          (or (:msg (ex-data e)) (ex-message e)))
                                     {:exit 3}))))]
    (case (count forms)
      0 (throw (ex-info "empty address; pass a form with --at" {:exit 3}))
      1 (first forms)
      (throw (ex-info (str "the address must be exactly one form; it contains "
                           (count forms))
                      {:exit 3})))))

(defn payload-forms [value]
  (let [forms (try (forms-in value)
                   (catch clojure.lang.ExceptionInfo e
                     (throw (ex-info (str "the payload does not parse: "
                                          (or (:msg (ex-data e)) (ex-message e)))
                                     {:exit 1}))))]
    (when (empty? forms)
      (throw (ex-info "empty payload; pass a form with --with" {:exit 3})))
    forms))

;; ---------------------------------------------------------------------------
;; Placeholders and the preservation guard

(defn expand-placeholders [text zero-sentinel percent-sentinel]
  (let [length (count text)
        out (StringBuilder.)]
    (loop [i 0]
      (if (>= i length)
        (str out)
        (let [c (.charAt text i)
              next-c (when (< (inc i) length) (.charAt text (inc i)))]
          (cond
            (and (= c \%) (= next-c \%))
            (do (.append out percent-sentinel) (recur (+ i 2)))
            (and (= c \%) (= next-c \0))
            (do (.append out zero-sentinel) (recur (+ i 2)))
            :else
            (do (.append out c) (recur (inc i)))))))))

(defn dead-leaf? [node]
  (or (= :comment (tag node))
      (= :regex (tag node))
      (and (= :token (tag node)) (string? (n/sexpr node)))))

(defn indexes-of [text needle]
  (loop [from 0 found []]
    (if-let [i (str/index-of text needle from)]
      (recur (+ i (count needle)) (conj found i))
      found)))

(defn sentinel-occurrences
  "Every sentinel occurrence with its span, kind, and whether it is live code.
  A %0 sentinel is live only as a whole token; a %% sentinel is live anywhere
  outside a string, regex, comment, or #_."
  [payload-text sentinels]
  (let [doc (parse-all payload-text)
        found (atom [])]
    (letfn [(walk [node dead]
              (let [dead' (or dead (dead-leaf? node) (= :uneval (tag node)))
                    text (n/string node)]
                (when-not (n/inner? node)
                  (doseq [[kind sentinel] sentinels
                          i (indexes-of text sentinel)]
                    (let [at (+ (node-start payload-text node) i)
                          standalone? (and (= :token (tag node))
                                           (= sentinel text))]
                      (swap! found conj
                             {:kind kind
                              :start at
                              :end (+ at (count sentinel))
                              :live? (and (not dead')
                                          (or (= :percent kind) standalone?))}))))
                (doseq [child (child-nodes node)]
                  (walk child dead'))))]
      (walk doc false)
      {:occurrences (vec (sort-by :start @found))})))

(defn apply-splices [text splices]
  (reduce (fn [result {:keys [start end replacement]}]
            (str (subs result 0 start) replacement (subs result end)))
          text
          (sort-by :start > splices)))

(defn expand-payload
  "Expand %0/%% and splice the anchor's text into every live %0."
  [payload anchor-text]
  (let [zero-sentinel (str "form.guard/Z" (random-uuid))
        percent-sentinel (str "form.guard/P" (random-uuid))
        expanded (expand-placeholders payload zero-sentinel percent-sentinel)
        {:keys [occurrences]} (sentinel-occurrences
                               expanded
                               [[:zero zero-sentinel] [:percent percent-sentinel]])
        final-text (apply-splices expanded
                                  (mapv (fn [{:keys [kind start end live?]}]
                                          {:start start
                                           :end end
                                           :replacement
                                           (cond
                                             (= :zero kind) (if live? anchor-text "%0")
                                             :else (if live? "%" "%%"))})
                                        occurrences))
        zeros (filter #(= :zero (:kind %)) occurrences)]
    (when (str/blank? final-text)
      (throw (ex-info "empty payload; pass a form with --with" {:exit 3})))
    {:text final-text
     :forms (payload-forms final-text)
     :has-placeholder? (boolean (seq zeros))
     :live? (boolean (some :live? zeros))}))

(defn placeholder-token? [node]
  (and (= :token (tag node))
       (not (str/starts-with? (n/string node) "\""))
       (contains? #{"%0" "%%"} (n/string node))))

(defn placeholder-tokens
  "Live %0 and %% tokens in parsed forms: not inside a string, a comment,
  a regex, or #_."
  [forms]
  (let [found (atom [])]
    (letfn [(walk [node dead]
              (let [dead (or dead (= :uneval (tag node)))]
                (when (and (not dead) (placeholder-token? node))
                  (swap! found conj (n/string node)))
                (doseq [child (form-children node)]
                  (walk child dead))))]
      (doseq [form forms] (walk form false)))
    @found))

(defn count-dropped
  "Count comment and #_ nodes inside [start,end)."
  [text start end]
  (let [doc (parse-all text)
        starts (line-starts text)
        counts (atom {:comments 0 :unevals 0})
        first-at (atom nil)]
    (letfn [(walk [node]
              (when-let [row (:row (meta node))]
                (let [s (node-start starts text node)
                      e (node-end starts text node)]
                  (when (and (>= s start) (<= e end))
                    (cond
                      (= :comment (tag node))
                      (do (swap! counts update :comments inc)
                          (when-not @first-at (reset! first-at [row (:col (meta node))])))
                      (= :uneval (tag node))
                      (do (swap! counts update :unevals inc)
                          (when-not @first-at (reset! first-at [row (:col (meta node))])))))))
              (doseq [child (child-nodes node)] (walk child)))]
      (walk doc))
    (assoc @counts :first @first-at)))

(defn describe-dropped [{:keys [comments unevals]}]
  (->> [(when (pos? comments)
          (str comments " comment" (when (not= 1 comments) "s")))
        (when (pos? unevals) (str unevals " #_"))]
       (remove nil?)
       (str/join " and ")))

(defn total-dropped [{:keys [comments unevals]}] (+ comments unevals))

(defn payload-dropped
  "Comments and #_ the written payload forms will not carry: nodes outside
  the form spans. The edit prints one warning per payload drop."
  [text]
  (let [doc (parse-all text)
        starts (line-starts text)
        remainder (apply-splices
                   text
                   (mapv (fn [form]
                           {:start (node-start starts text form)
                            :end (node-end starts text form)
                            :replacement " "})
                         (significant (n/children doc))))]
    (count-dropped remainder 0 (count remainder))))

;; ---------------------------------------------------------------------------
;; Pairs and parity

(defn binding-vector? [node index]
  (and (= :vector (tag node))
       (when-let [entry (entry-by-node index node)]
         (let [parent (:node (:parent entry))]
           (and parent
                (= :list (tag parent))
                (let [children (significant (n/children parent))
                      head (first children)]
                  (and head
                       (= :token (tag head))
                       (contains? binding-heads (n/string head))
                       (= node (second children)))))))))

(defn pair-collection? [node index]
  (or (= :map (tag node)) (binding-vector? node index)))

(defn parity-count [node]
  (reduce (fn [acc child]
            (cond
              (= :uneval (tag child)) acc
              (conditional-splicing? child) acc
              :else (inc acc)))
          0
          (significant (n/children node))))

(defn parity-violations [index]
  (->> (:entries index)
       (filter (fn [entry]
                 (let [node (:node entry)]
                   (and (pair-collection? node index)
                        (odd? (parity-count node))))))
       (mapv (fn [entry]
               (let [node (:node entry)]
                 {:row (:row (meta node)) :col (:col (meta node))})))
       (sort-by (juxt :row :col))
       vec))

(defn offset->pos
  "The 1-based row and column of an offset in text."
  [starts offset]
  (loop [row 1
         starts starts]
    (if (and (next starts) (<= (second starts) offset))
      (recur (inc row) (next starts))
      [row (inc (- offset (first starts)))])))

(defn shift-violations
  "Map before-edit positions through the replaced span. A violation before the
  span keeps its position; one at the span start stays at the start; one after
  the span moves by the payload's length delta; one inside the replaced text is
  dropped."
  [violations text span edited]
  (let [starts (line-starts text)
        new-starts (line-starts edited)
        start (:start span)
        end (:end span)
        delta (- (count (:text span)) (- end start))]
    (->> violations
         (keep (fn [{:keys [row col]}]
                 (let [offset (pos->offset starts text row col)]
                   (cond
                     (< offset start) [row col]
                     (>= offset end) (offset->pos new-starts (+ offset delta))
                     (= offset start) (offset->pos new-starts start)
                     :else nil))))
         (mapv (fn [[row col]] {:row row :col col}))
         (sort-by (juxt :row :col))
         vec)))

(defn new-violations
  "The violations the edit introduced. Names each after-scan violation at a
  position the shifted before-scan did not have, so a pre-existing violation
  the edit moved does not read as new."
  [before after]
  (let [known (set (map (juxt :row :col) before))]
    (vec (remove #(known ((juxt :row :col) %)) after))))

;; ---------------------------------------------------------------------------
;; Diff

(defn diff-ops
  "Prefix/suffix trim, LCS over the middle, 250k-cell cap."
  [old-lines new-lines]
  (let [old-lines (vec old-lines)
        new-lines (vec new-lines)
        prefix (loop [i 0]
                 (if (and (< i (count old-lines)) (< i (count new-lines))
                          (= (nth old-lines i) (nth new-lines i)))
                   (recur (inc i))
                   i))
        old-rest (subvec old-lines prefix)
        new-rest (subvec new-lines prefix)
        suffix-len (loop [i 0]
                     (if (and (< i (count old-rest)) (< i (count new-rest))
                              (= (nth old-rest (- (count old-rest) 1 i))
                                 (nth new-rest (- (count new-rest) 1 i))))
                       (recur (inc i))
                       i))
        a (subvec old-rest 0 (- (count old-rest) suffix-len))
        b (subvec new-rest 0 (- (count new-rest) suffix-len))
        equal-prefix (map (fn [line] [:equal line]) (subvec old-lines 0 prefix))
        equal-suffix (map (fn [line] [:equal line])
                          (subvec old-rest (- (count old-rest) suffix-len)))]
    (cond
      (or (empty? a) (empty? b))
      (vec (concat equal-prefix
                   (map (fn [line] [:delete line]) a)
                   (map (fn [line] [:insert line]) b)
                   equal-suffix))

      (> (* (count a) (count b)) 250000)
      (vec (concat equal-prefix
                   (map (fn [line] [:delete line]) a)
                   (map (fn [line] [:insert line]) b)
                   equal-suffix))

      :else
      (let [rows (inc (count a))
            cols (inc (count b))
            dp (reduce (fn [table i]
                         (assoc table i (vec (repeat cols 0))))
                       (vec (repeat rows nil))
                       (range rows))
            filled (reduce (fn [table i]
                             (reduce (fn [table j]
                                       (assoc-in table [i j]
                                                 (cond
                                                   (= i (count a)) 0
                                                   (= j (count b)) 0
                                                   (= (nth a i) (nth b j))
                                                   (+ 1 (get-in table [(inc i) (inc j)]))
                                                   :else
                                                   (max (get-in table [(inc i) j])
                                                        (get-in table [i (inc j)])))))
                                     table
                                     (range (dec cols) -1 -1)))
                           dp
                           (range (dec rows) -1 -1))
            middle (loop [i 0 j 0 ops []]
                     (cond
                       (and (= i (count a)) (= j (count b))) ops
                       (and (< i (count a)) (< j (count b))
                            (= (nth a i) (nth b j)))
                       (recur (inc i) (inc j) (conj ops [:equal (nth a i)]))
                       (and (< j (count b))
                            (or (= i (count a))
                                (> (get-in filled [i (inc j)])
                                   (get-in filled [(inc i) j]))))
                       (recur i (inc j) (conj ops [:insert (nth b j)]))
                       :else
                       (recur (inc i) j (conj ops [:delete (nth a i)]))))]
        (vec (concat equal-prefix middle equal-suffix))))))

(defn lines-of [text]
  (let [lines (str/split text #"\n" -1)]
    (if (and (seq lines) (= "" (peek lines)))
      (pop lines)
      lines)))

(defn unified-diff
  "Unified diff with three context lines; nil when the texts are equal."
  [path old-text new-text]
  (let [ops (diff-ops (lines-of old-text)
                      (lines-of new-text))
        changes (keep-indexed (fn [i op] (when (not= :equal (first op)) i)) ops)]
    (when (seq changes)
      (let [context 3
            ranges (reduce (fn [acc i]
                             (let [start (max 0 (- i context))
                                   end (min (count ops) (+ i context 1))]
                               (if-let [previous (peek acc)]
                                 (if (<= start (second previous))
                                   (conj (pop acc) [(first previous)
                                                    (max (second previous) end)])
                                   (conj acc [start end]))
                                 [[start end]])))
                           []
                           changes)
            ops-vec (vec ops)
            old-count-before (fn [end]
                               (count (remove (fn [[op]] (= :insert op))
                                              (subvec ops-vec 0 end))))
            new-count-before (fn [end]
                               (count (remove (fn [[op]] (= :delete op))
                                              (subvec ops-vec 0 end))))
            body (mapcat (fn [[start end]]
                           (let [slice (subvec ops-vec start end)
                                 old-count (count (remove (fn [[op]] (= :insert op)) slice))
                                 new-count (count (remove (fn [[op]] (= :delete op)) slice))]
                             (cons (str "@@ -" (inc (old-count-before start)) "," old-count
                                        " +" (inc (new-count-before start)) "," new-count " @@")
                                   (map (fn [[op line]]
                                          (str (case op :equal " " :delete "-" :insert "+") line))
                                        slice))))
                         ranges)]
        (vec (concat [(str "--- a/" path) (str "+++ b/" path)] body))))))

;; ---------------------------------------------------------------------------
;; Encoding, line endings, files

(defn decode-utf8 [raw-bytes]
  (let [decoder (doto (.newDecoder (Charset/forName "UTF-8"))
                  (.onMalformedInput CodingErrorAction/REPORT)
                  (.onUnmappableCharacter CodingErrorAction/REPORT))]
    (try
      (str (.decode decoder (ByteBuffer/wrap raw-bytes)))
      (catch CharacterCodingException _ nil))))

(defn eol-kind [text]
  (let [crlf (count (re-seq #"\r\n" text))
        lf (count (re-seq #"(?<![\r])\n" text))
        cr (count (re-seq #"\r(?!\n)" text))]
    (cond
      (pos? cr) :mixed
      (and (pos? crlf) (pos? lf)) :mixed
      (pos? crlf) :crlf
      :else :lf)))

(defn strip-bom [text]
  (if (str/starts-with? text "\uFEFF")
    [(subs text 1) true]
    [text false]))

(defn restore-eol [text kind]
  (if (= :crlf kind) (str/replace text "\n" "\r\n") text))

(defn normalize-eol [text mode]
  (let [crlf (count (re-seq #"\r\n" text))
        lf (count (re-seq #"(?<!\r)\n" text))]
    (case mode
      ;; A lone \r is a line ending too: fold it into the majority style.
      :keep-majority (if (> crlf lf)
                       (-> text (str/replace #"\r(?!\n)" "\n")
                           (str/replace #"\r\n" "\n")
                           (str/replace #"\n" "\r\n"))
                       (-> text (str/replace #"\r\n" "\n")
                           (str/replace #"\r" "\n")))
      :normalize (-> text (str/replace #"\r\n" "\n")
                     (str/replace #"\r" "\n"))
      (fail 3 (str "unknown --eol mode " mode
                   "; use keep-majority or normalize")))))

(defn settle-final-newline [text had-final?]
  (cond
    (= text "") ""
    had-final? (if (str/ends-with? text "\n") text (str text "\n"))
    :else (if (str/ends-with? text "\n") (str/replace text #"\n+\z" "") text)))

(defn regular-file? [path]
  (try (Files/isRegularFile path (make-array LinkOption 0))
       (catch Exception _ false)))

(defn file-mode [path]
  (try (Files/getPosixFilePermissions path (make-array LinkOption 0))
       (catch Exception _ nil)))

(defn file-state [path]
  (let [real (fs/path (fs/real-path path))
        attrs (Files/readAttributes real BasicFileAttributes (make-array LinkOption 0))]
    {:real (str real)
     :size (.size attrs)
     :mtime (.lastModifiedTime attrs)
     :file-key (.fileKey attrs)
     :link (when (fs/sym-link? path) (str (fs/read-link path)))}))

(defn read-source [path]
  (when-not (fs/exists? path)
    (throw (ex-info (str "cannot read " path ": no such file") {:exit 4})))
  (let [real (try (fs/real-path path)
                  (catch Exception _ nil))]
    (when-not (and real (regular-file? real))
      (throw (ex-info (str "not a regular file: " path) {:exit 4})))
    (when-not (fs/readable? real)
      (throw (ex-info (str "cannot read " path) {:exit 4})))
    (let [text (decode-utf8 (Files/readAllBytes real))]
      (when (nil? text)
        (throw (ex-info (str "invalid UTF-8 in " path) {:exit 4})))
      {:path path :text text :state (file-state path)})))

(defn extended-attributes? [path]
  (try
    (boolean (seq (Files/readAttributes (fs/path (fs/real-path path)) "user:*"
                                        (make-array LinkOption 0))))
    (catch Exception _ false)))

(defn run-hook! [path]
  ;; Fixture hooks. Armed only when the test runner also sets
  ;; CLJ_FORM_TEST_NONCE, so a stray CLJ_FORM_TEST_HOOK in a user environment
  ;; cannot touch the file.
  (when (System/getenv "CLJ_FORM_TEST_NONCE")
    (case (System/getenv "CLJ_FORM_TEST_HOOK")
      "concurrent-change"
      (let [real (str (fs/real-path path))]
        (spit real (str (slurp real) ";; concurrent write\n")))
      "repoint-symlink"
      (when (fs/sym-link? path)
        (let [target (fs/file (fs/parent path) "repointed.txt")]
          (when-not (fs/exists? target) (spit target "repointed\n"))
          (fs/delete path)
          (fs/create-sym-link path "repointed.txt")))
      nil)))

(defn write-atomic!
  "Write text over path, following a symlink and preserving the mode.
  expected is the state captured when the file was read; any difference after
  the hook is a concurrent change."
  [path text & [expected]]
  (try
    (let [original (fs/path (fs/real-path path))
          expected (or expected (file-state path))]
      (when-not (fs/writable? original)
        (throw (ex-info (str "target is not writable: " path) {:exit 4})))
      (let [xattrs (extended-attributes? path)]
        (run-hook! path)
        (let [after (file-state path)]
          (when (or (not= (:size expected) (:size after))
                    (not= (:mtime expected) (:mtime after))
                    (not= (:file-key expected) (:file-key after))
                    (not= (:real expected) (:real after))
                    (not= (:link expected) (:link after)))
            (throw (ex-info "file changed since read; re-read and retry" {:exit 4}))))
        (let [temp (Files/createTempFile (fs/path (fs/parent (str original))) ".clj-form-" ".tmp"
                                         (make-array java.nio.file.attribute.FileAttribute 0))]
          (try
            (when-let [mode (file-mode original)]
              (Files/setPosixFilePermissions temp mode))
            (Files/write temp (.getBytes text "UTF-8")
                         (make-array java.nio.file.OpenOption 0))
            (try
              (Files/move temp original
                          (into-array CopyOption [StandardCopyOption/ATOMIC_MOVE
                                                  StandardCopyOption/REPLACE_EXISTING]))
              (catch IOException e
                (when-not (str/ends-with? (.getName (class e)) "AtomicMoveNotSupportedException")
                  (throw e))
                (Files/move temp original
                            (into-array CopyOption [StandardCopyOption/REPLACE_EXISTING]))))
            (when xattrs
              (warn! "extended attributes were not copied"))
            (finally
              (try (Files/deleteIfExists temp) (catch Exception _ nil)))))))
    (catch IOException e
      (throw (ex-info (str "cannot write " path ": " (ex-message e)) {:exit 4})))))

(defn parity-file? [file]
  (contains? #{".clj" ".cljs" ".cljc"} (suffix file)))

;; ---------------------------------------------------------------------------
;; cljfmt

(defn cljfmt-run [dir args input]
  (try
    (let [{:keys [exit out err]}
          (binding [*err* (java.io.StringWriter.)]
            (apply process/shell {:in input :out :string :err :string :dir (str dir)
                                  :continue true}
                   "cljfmt" args))]
      {:exit exit :out out :err err})
    (catch java.io.IOException _ nil)))

(defn format-text [original edited dir no-format?]
  (if no-format?
    {:text edited :formatted false}
    (let [check (cljfmt-run dir ["check" "-"] original)]
      (cond
        (nil? check)
        {:text edited :formatted false
         :warning "cljfmt not found; skipped formatting"}

        (= 0 (:exit check))
        (let [fix (cljfmt-run dir ["fix" "-"] edited)]
          (cond
            (nil? fix)
            {:text edited :formatted false
             :error {:exit 1 :msg "cljfmt failed; nothing was written"}}

            (not= 0 (:exit fix))
            {:text edited :formatted false
             :error {:exit 1
                     :msg (str "cljfmt failed (exit " (:exit fix) "); nothing was written"
                               "; hint: pass --no-format to skip formatting")
                     :debug [(:out fix) (:err fix)]}}

            :else
            (let [out (:out fix)
                  parsed (try (forms-in out) (catch Exception _ nil))]
              (if (nil? parsed)
                {:text edited :formatted false
                 :error {:exit 1
                         :msg (str "cljfmt output does not parse; nothing was written"
                                   "; hint: pass --no-format to skip formatting")
                         :debug [out (:err fix)]}}
                {:text out :formatted true}))))

        (= 1 (:exit check))
        {:text edited :formatted false}

        :else
        {:text edited :formatted false
         :error {:exit 1
                 :msg (str "cljfmt failed (exit " (:exit check) "); nothing was written"
                           "; hint: pass --no-format to skip formatting")
                 :debug [(:out check) (:err check)]}}))))

;; ---------------------------------------------------------------------------
;; Layout

(defn direct-child [entry c]
  (loop [e entry]
    (if (identical? (:parent e) c) (:node e) (recur (:parent e)))))

(defn collection-of [entry]
  (loop [parent (:parent entry)]
    (cond
      (nil? parent) nil
      (= :forms (tag (:node parent))) nil
      (collection-entry? (:node parent)) parent
      :else (recur (:parent parent)))))

(defn sibling-nodes [c-entry] (vec (n/children (:node c-entry))))

(defn significant-siblings [c-entry] (significant (sibling-nodes c-entry)))

(defn unit-position [c-entry node]
  (let [target (node-key node)]
    (first (keep-indexed (fn [i candidate]
                           (when (= target (node-key candidate)) i))
                         (significant-siblings c-entry)))))

(defn pair-side [c-entry node]
  (when-let [position (unit-position c-entry node)]
    (if (even? position) :key :value)))

(defn forms-text [forms] (mapv n/string forms))

(defn join-block [forms indent]
  (str/join (str "\n" indent) (forms-text forms)))

(defn pair-blocks [forms indent single?]
  (if single?
    (str/join " " (forms-text forms))
    (->> (partition-all 2 forms)
         (mapv #(str/join " " (forms-text %)))
         (str/join (str "\n" indent)))))

(defn tail-clean? [tail]
  (or (str/blank? tail) (re-matches #"[\s,\]\}\)]*" tail)))

(defn place-before [text node block indent]
  (let [pos (node-start text node)
        ins (attached-comment-start text pos)
        line-start (line-start-of text ins)]
    (if (str/blank? (subs text line-start ins))
      {:start line-start :end line-start :text (str indent block "\n")}
      {:start ins :end ins :text (str "\n" indent block "\n" indent)})))

(defn place-after [text node block indent]
  (let [pos (or (trailing-comment-end text (node-end text node))
                (node-end text node))]
    (if (tail-clean? (subs text pos (line-end-of text pos)))
      {:start pos :end pos :text (str "\n" indent block)}
      {:start pos :end pos :text (str "\n" indent block "\n" indent)})))

(defn place-inline-before [text node block]
  (let [pos (node-start text node)]
    {:start pos :end pos :text (str block " ")}))

(defn place-inline-after [text node block]
  (let [pos (node-end text node)]
    {:start pos :end pos :text (str " " block)}))

(defn pair-nodes [c-entry node]
  (let [nodes (significant-siblings c-entry)
        position (unit-position c-entry node)]
    (if (odd? position)
      [(nth nodes (dec position)) node]
      [node])))

(defn insert-into-collection [text index c-entry ref-node forms {:keys [side append?]}]
  (let [cnode (:node c-entry)
        unit (when ref-node
               (direct-child (or (entry-by-node index ref-node)
                                 {:node ref-node :parent nil})
                             c-entry))
        pair? (pair-collection? cnode index)
        single? (single-line? cnode)
        indent (indent-string cnode)
        block (if pair? (pair-blocks forms indent single?) (join-block forms indent))]
    (cond
      (empty-collection? cnode)
      (let [{:keys [start end]} (inner-bounds text cnode)]
        {:start start :end end :text block})

      append?
      (if-let [last-node (last (significant-siblings c-entry))]
        (if single?
          (place-inline-after text last-node block)
          (place-after text last-node block indent))
        (let [{:keys [start end]} (inner-bounds text cnode)]
          {:start start :end end :text block}))

      pair?
      (let [[key-node value-node] (pair-nodes c-entry unit)]
        (case side
          :before (if single?
                    (place-inline-before text key-node block)
                    (place-before text key-node block indent))
          :after (if single?
                   (place-inline-after text value-node block)
                   (place-after text value-node block indent))))

      :else
      (case side
        :before (if single?
                  (place-inline-before text unit block)
                  (place-before text unit block indent))
        :after (if single?
                 (place-inline-after text unit block)
                 (place-after text unit block indent))))))

(defn top-level-insert-span [text node forms side]
  (let [block (str/join "\n\n" (forms-text forms))]
    (case side
      :before
      (let [ins (attached-comment-start text (node-start text node))
            ws-start (skip-ws-backward text ins)
            previous? (pos? ws-start)]
        {:start ws-start :end ins
         :text (str (when previous? "\n\n") block "\n\n")})
      :after
      (let [unit-end (or (trailing-comment-end text (node-end text node))
                         (node-end text node))
            ws-end (skip-ws-forward text unit-end)]
        {:start unit-end :end ws-end
         :text (str "\n\n" block (when (< ws-end (count text)) "\n\n"))}))))

(defn insert-span [text index entry forms side]
  (if-let [c-entry (collection-of entry)]
    (insert-into-collection text index c-entry (:node entry) forms {:side side})
    (top-level-insert-span text (:node entry) forms side)))

(defn append-span [text index c-entry forms]
  (insert-into-collection text index c-entry nil forms {:append? true}))

;; ---------------------------------------------------------------------------
;; Removal

(defn top-level-removal-span [text doc entry]
  (let [forms (vec (remove #(= :uneval (tag %)) (significant (n/children doc))))
        node (:node entry)
        position (first (keep-indexed (fn [i candidate]
                                        (when (= (node-key candidate) (node-key node)) i))
                                      forms))
        unit-end (or (trailing-comment-end text (node-end text node))
                     (node-end text node))]
    (cond
      (nil? position)
      (throw (ex-info "no form to edit in this file" {:exit 2}))

      (= 1 (count forms))
      {:start 0 :end (count text) :text ""}

      (zero? position)
      {:start (node-start text node) :end (skip-ws-forward text unit-end) :text ""}

      (= position (dec (count forms)))
      {:start (skip-ws-backward text (node-start text node)) :end unit-end :text ""}

      :else
      {:start (node-start text node) :end (skip-ws-forward text unit-end) :text ""})))

(defn collection-removal-span [text c-entry node index]
  (let [pair? (pair-collection? (:node c-entry) index)
        nodes (significant-siblings c-entry)
        units (if pair?
                (mapv vec (partition-all 2 nodes))
                (mapv vector nodes))
        position (first (keep-indexed (fn [i unit]
                                        (when (some (fn [candidate]
                                                      (= (node-key candidate)
                                                         (node-key node)))
                                                    unit)
                                          i))
                                      units))]
    (when (nil? position)
      (throw (ex-info "no form to edit in this collection" {:exit 2})))
    (let [unit (nth units position)
          first-node (first unit)
          last-node (last unit)
          unit-end (or (trailing-comment-end text (node-end text last-node))
                       (node-end text last-node))]
      (cond
        (zero? position)
        {:start (node-start text first-node)
         :end (skip-ws-forward text unit-end)
         :text ""}

        (= position (dec (count units)))
        {:start (skip-ws-backward text (node-start text first-node))
         :end unit-end
         :text ""}

        :else
        {:start (node-start text first-node)
         :end (skip-ws-forward text unit-end)
         :text ""}))))

(defn removal-span [text doc index entry]
  (if-let [c-entry (collection-of entry)]
    (collection-removal-span text c-entry (:node entry) index)
    (top-level-removal-span text doc entry)))

;; ---------------------------------------------------------------------------
;; Address resolution

(defn node->entry [index node]
  (or (entry-by-node index node)
      (throw (ex-info "no form to edit in this file" {:exit 2}))))

(defn match-list [file found]
  (str/join ", "
            (map (fn [entry]
                   (let [node (:node entry)]
                     (str file ":" (:row (meta node)) ":"
                          (:col (meta node)) " " (preview node))))
                 found)))

(defn resolve-at [index address include-uneval file]
  (let [found (filterv #(matches? (:node %) address)
                       (candidates index include-uneval))]
    (cond
      (empty? found)
      (let [hint (when (re-matches #"\d+" (n/string address))
                   (let [line (parse-long (n/string address))]
                     (when (and line
                                (some (fn [entry]
                                        (and (= line (:row (meta (:node entry))))
                                             (contains? line-tags (tag (:node entry)))))
                                      (:entries index)))
                       (str "; hint: did you mean --line " line "?"))))]
        (fail 2 (str "no match for " (preview address) (or hint ""))))
      (= 1 (count found))
      (first found)
      :else
      (fail 2 (str "ambiguous address: " (count found) " matches: "
                   (match-list file found)
                   "; pass a narrower address")))))

(defn resolve-line [index line include-uneval]
  (when-not (and line (pos? line))
    (usage! "--line needs a positive integer"))
  (let [found (filterv (fn [entry]
                         (and (contains? line-tags (tag (:node entry)))
                              (= line (:row (meta (:node entry))))))
                       (candidates index include-uneval))
        shallowest (when (seq found) (apply min (map :depth found)))
        top (filterv #(= shallowest (:depth %)) found)]
    (cond
      (empty? top)
      (let [hint (when (some (fn [entry]
                               (and (:dead entry)
                                    (form? (:node entry))
                                    (= line (:row (meta (:node entry))))))
                             (:entries index))
                   "; hint: use --include-uneval to address a form inside #_")]
        (fail 2 (str "no form starts on line " line (or hint ""))))
      (= 1 (count top))
      (first top)
      :else
      (fail 2 (str "two forms start on line " line " at columns "
                   (str/join " and " (map #(:col (meta (:node %))) top))
                   "; pass --at instead")))))

(defn branch-keyword
  "The keyword that labels branch-node in its conditional's list."
  [list-node branch-node]
  (let [siblings (significant (child-nodes list-node))
        position (first (keep-indexed (fn [i sibling]
                                        (when (identical? sibling branch-node) i))
                                      siblings))]
    (when (and position (pos? position))
      (feature-key (nth siblings (dec position))))))

(defn reader-branch
  "The [conditional branch-keyword] that holds node, or nil when node is not
  inside a reader conditional."
  [index node]
  (loop [entry (entry-by-node index node)
         path []]
    (when-let [parent (:parent entry)]
      (let [parent-node (:node parent)]
        (if (or (conditional? parent-node) (conditional-splicing? parent-node))
          (when-let [branch-node (peek path)]
            [parent-node (branch-keyword (:node entry) branch-node)])
          (recur parent (conj path (:node entry))))))))

(defn distinct-branches?
  "True when every node sits in a different branch of the same reader
  conditional."
  [index nodes]
  (let [places (mapv #(reader-branch index %) nodes)]
    (and (<= 2 (count places))
         (every? some? places)
         (apply identical? (map first places))
         (= (count places) (count (set (map second places)))))))

(defn duplicate-var-hint
  "How to break a duplicate --var name: a reader-conditional branch when the
  copies sit in different branches, otherwise a line when their start rows
  differ, otherwise the form text."
  [index found]
  (let [nodes (mapv :node found)
        rows (mapv #(:row (meta %)) nodes)]
    (cond
      (distinct-branches? index nodes)
      "pass --feature to pick a reader-conditional branch"
      (apply distinct? rows)
      (str "pass --line " (first rows) " to pick one")
      :else
      "pass --at with one of these forms")))

(defn resolve-var [index doc var-name file]
  (let [found (filterv #(= var-name (:name %)) (var-candidates doc))]
    (cond
      (empty? found) (fail 2 (str "no var named " var-name))
      (= 1 (count found)) (node->entry index (:node (first found)))
      :else
      (fail 2 (str "duplicate var " var-name ": "
                   (str/join " and "
                             (map (fn [{:keys [node]}]
                                    (str file ":" (:row (meta node)) ":"
                                         (:col (meta node))))
                                  found)))
            (duplicate-var-hint index found)))))

(defn name-value? [value]
  (and (string? value) (pos? (count value))
       (contains? symbol-start (subs value 0 1))))

(defn level-number [values levels]
  (inc (- (count values) (count levels))))

(defn name-candidates
  "Vars a --in name matches at the top level or inside root's subtree."
  [index doc root value include-uneval]
  (if (nil? root)
    (filterv #(= value (:name %)) (var-candidates doc include-uneval))
    (->> (subtree-candidates index root include-uneval)
         (keep (fn [entry]
                 (when-let [form (var-form (:node entry))]
                   (when (= value (:name form))
                     {:node (:node entry)})))))))

(defn dead-candidate? [index candidate]
  (:dead (entry-by-node index (:node candidate))))

(defn name-missing-hint
  "The recovery hint for a --in name nothing matched, when --include-uneval
  would find it."
  [index doc root value include-uneval]
  (when (and (not include-uneval)
             (seq (name-candidates index doc root value true)))
    "use --include-uneval to address a var inside #_"))

(defn name-ambiguous-hint
  [index root found include-uneval]
  (let [dead (filterv #(dead-candidate? index %) found)]
    (cond
      (and include-uneval (seq dead) (< (count dead) (count found)))
      "drop --include-uneval for the live var, or pass --at"
      (nil? root)
      "pass --at with one of these forms"
      :else
      "pass a narrower scope")))

(defn resolve-in-level [index doc include-uneval root value values levels file]
  (if (name-value? value)
    (let [found (name-candidates index doc root value include-uneval)]
      (cond
        (empty? found)
        (fail 2 (str "--in level " (level-number values levels)
                     " matched nothing: no var named " value)
              (name-missing-hint index doc root value include-uneval))
        (= 1 (count found)) (node->entry index (:node (first found)))
        :else
        (fail 2 (str "--in level " (level-number values levels)
                     " is ambiguous: " (count found) " vars named " value
                     ": " (match-list file found))
              (name-ambiguous-hint index root found include-uneval))))
    (let [address (address-form value)
          scope (if (nil? root)
                  (candidates index include-uneval)
                  (subtree-candidates index root include-uneval))
          found (filterv #(matches? (:node %) address) scope)]
      (cond
        (empty? found)
        (let [outside? (seq (filterv #(matches? (:node %) address)
                                     (candidates index include-uneval)))]
          (fail 2 (str "--in level " (level-number values levels)
                       " matched nothing"
                       (when outside? "; the form exists outside the scope"))))
        (= 1 (count found)) (first found)
        :else
        (fail 2 (str "--in level " (level-number values levels)
                     " is ambiguous: " (count found) " matches: "
                     (match-list file found)
                     "; pass a narrower scope"))))))

(defn resolve-with-in [index doc include-uneval values address file]
  (let [root (loop [levels values root nil]
               (if (empty? levels)
                 root
                 (recur (rest levels)
                        (resolve-in-level index doc include-uneval root
                                          (first levels) values levels file))))]
    (when root
      (let [found (filterv #(matches? (:node %) address)
                           (subtree-candidates index root include-uneval))]
        (case (count found)
          0 (let [outside? (seq (filterv #(matches? (:node %) address)
                                         (candidates index include-uneval)))]
              (if outside?
                (fail 2 "the address matched only outside the --in scope")
                (fail 2 (str "no match for " (preview address)))))
          1 (first found)
          (fail 2 (str "ambiguous address inside the --in scope: "
                       (count found) " matches: " (match-list file found)
                       "; pass a narrower address")))))))

(defn resolve-anchor [index doc opts include-uneval file]
  (let [kind (require-address opts)]
    (if (seq (:in opts))
      (resolve-with-in index doc include-uneval (:in opts)
                       (address-form (take-value opts :at)) file)
      (case kind
        :at (resolve-at index (address-form (take-value opts :at)) include-uneval file)
        :line (resolve-line index (take-value opts :line) include-uneval)
        :var (resolve-var index doc (take-value opts :var) file)))))

;; ---------------------------------------------------------------------------
;; Command plumbing

(defn fail [exit message & [hint]]
  (throw (ex-info message {:exit exit :hint hint})))

(defn usage! [message]
  (fail 3 (str message "; run clj-form --help")))

(defn take-value [opts opt-key]
  (let [value (get opts opt-key)]
    (when (or (nil? value) (true? value) (= "" value))
      (usage! (str "--" (name opt-key) " needs a value")))
    value))

(defn require-address [opts]
  (let [given (filterv #(some? (get opts %)) [:at :line :var])]
    (case (count given)
      0 (usage! "pass exactly one of --at, --line, and --var")
      1 (first given)
      (usage! (str "pass exactly one of --at, --line, and --var (got "
                   (str/join " and " (map #(str "--" (name %)) given)) ")")))))

(defn suffix [file]
  (when-let [match (re-find #"(\.[^./\\]+)$" (str file))]
    (str/lower-case (match 1))))

(defn check-suffix! [file var-allowed?]
  (when-not (contains? #{".clj" ".cljs" ".cljc" ".edn"} (suffix file))
    (usage! (str "unsupported file suffix for " file
                 "; use .clj, .cljs, .cljc, or .edn")))
  (when (and var-allowed? (= ".edn" (suffix file)))
    (usage! "--var is not available for .edn")))

(defn read-payload [opts]
  (let [value (take-value opts :with)]
    (if (not= "-" value)
      value
      (do
        (when (System/console)
          (usage! "reading stdin would block; pass the form as an argument or pipe it"))
        (let [input (slurp *in*)]
          (when (str/blank? input)
            (usage! "empty payload; pass a form with --with"))
          input)))))

(def ^:private help-text
  (str/join
   "\n"
   ["clj-form: structural editing of one Clojure file"
    ""
    "Usage:"
    "  clj-form check   <file>..."
    "  clj-form replace <file> ADDR --with '<form>'"
    "  clj-form insert  <file> ADDR (--before|--after) --with '<form>...'"
    "  clj-form append  <file> ADDR --with '<form>...'"
    "  clj-form remove  <file> ADDR"
    "  clj-form --help"
    "  clj-form --version"
    ""
    "ADDR is exactly one of:"
    "  --at '<form>'        match one form by tree equality"
    "  --line <n>           the shallowest form starting on line n"
    "  --var <name>         a top-level definition, or ns"
    ""
    "Narrowing:"
    "  --in <name|form>     narrow --at; repeat for nested scopes"
    ""
    "Flags:"
    "  --with '<form>'      the payload; - reads stdin"
    "  --before, --after    insert on one side of the address"
    "  --dry-run            print the diff; write nothing"
    "  --no-format          skip cljfmt"
    "  --include-uneval     address inside #_"
    "  --force              drop comments or #_ from the edited span"
    "  --eol <mode>         mixed EOL: keep-majority or normalize"
    "  --feature <name>     .cljc reader-conditional branch, e.g. :clj"
    "  --help               this text"
    "  --version            print the version"
    ""
    "Exit codes: 0 ok, 1 parse or validity, 2 no match or ambiguous,"
    "            3 usage, 4 I/O, 5 refused."
    ""]))

(def ^:private synopsis
  "usage: clj-form (check <file>... | replace|insert|append|remove <file> ADDR ...)")

(defn print-help! []
  (println help-text)
  0)

(defn print-version! []
  (println VERSION)
  0)

(def ^:private cli-spec
  {:at {:ref "<form>" :coerce (fn [value] value)}
   :line {:ref "<n>" :coerce parse-long}
   :var {:ref "<name>" :coerce (fn [value] value)}
   :with {:ref "<form>" :coerce (fn [value] value)}
   :before {:ref nil}
   :after {:ref nil}
   :dry-run {:ref nil}
   :no-format {:ref nil}
   :include-uneval {:ref nil}
   :force {:ref nil}
   :eol {:ref "<mode>" :coerce (fn [value] (keyword (str/replace value #"^:" "")))}
   :feature {:ref "<name>" :coerce (fn [value] (keyword (str/replace value #"^:" "")))}
   :help {:ref nil}
   :version {:ref nil}})

(defn extract-repeat [args]
  (loop [remaining (vec args) values [] out []]
    (if (empty? remaining)
      {:values values :args out}
      (let [arg (first remaining)]
        (cond
          (and (= "--in" arg) (nil? (next remaining)))
          (usage! "--in needs a value")

          (and (= "--in" arg) (next remaining))
          (recur (vec (nnext remaining)) (conj values (second remaining)) out)

          (and (string? arg) (str/starts-with? arg "--in="))
          (recur (vec (next remaining)) (conj values (subs arg 5)) out)

          :else
          (recur (vec (next remaining)) values (conj out arg)))))))

(defn parse-args [args]
  (let [{:keys [values args]} (extract-repeat args)
        parsed (try
                 (cli/parse-args args {:spec cli-spec :restrict true})
                 (catch Exception e
                   (usage! (str "unknown flag: "
                                (str/replace (.getMessage e)
                                             #"^Unknown option: " "")))))]
    {:opts (assoc (:opts parsed) :in values)
     :positional (:args parsed)}))

(defn allowed-flags [command]
  (case command
    :check #{:eol :feature}
    :replace #{:at :line :var :in :with :dry-run :no-format :include-uneval :force :eol :feature}
    :insert #{:at :line :var :in :with :before :after :dry-run :no-format :include-uneval :eol :feature}
    :append #{:at :line :var :in :with :dry-run :no-format :include-uneval :eol :feature}
    :remove #{:at :line :var :in :dry-run :no-format :include-uneval :force :eol :feature}))

(defn flag-present? [[_ value]]
  (cond
    (nil? value) false
    (coll? value) (boolean (seq value))
    (false? value) false
    :else true))

(defn check-flags! [command opts]
  (let [allowed (conj (allowed-flags command) :help :version)]
    (doseq [flag (keys (filter flag-present? opts))]
      (when-not (contains? allowed flag)
        (usage! (str (name command) " does not accept --" (name flag)))))
    (when (seq (:in opts))
      (when-not (:at opts)
        (usage! "--in requires --at")))))

(defn command-name [token]
  (case token
    "check" :check
    "replace" :replace
    "insert" :insert
    "append" :append
    "remove" :remove
    nil))

;; ---------------------------------------------------------------------------
;; Preview and diff output

(defn preview [node]
  (let [text (str/trim (str/replace (n/string node) #"\s+" " "))]
    (if (> (count text) 60)
      (str (subs text 0 60) "\u2026")
      text)))

(defn print-diff! [diff]
  (let [cap 40
        shown (take cap diff)]
    (doseq [line shown] (println line))
    (when (> (count diff) cap)
      (println (str "\u2026 " (- (count diff) cap) " more lines")))))

(defn echo! [file node]
  (println (str "matched: " file ":" (:row (meta node)) ":"
                (:col (meta node)) " " (preview node))))

;; ---------------------------------------------------------------------------
;; Logging

(defonce ^:private log-state (atom {}))

(defn log! [log-key value] (swap! log-state assoc log-key value))

(defn write-log! [exit wall-ms]
  (when-let [path (System/getenv "CLJ_FORM_LOG")]
    (try
      (let [data (merge @log-state {:exit exit :wall_ms wall-ms :version VERSION
                                    :ts (str (java.time.Instant/now))})]
        (spit path (str (json/generate-string data) "\n") :append true))
      (catch Exception _ (warn! (str "cannot write CLJ_FORM_LOG " path))))))

;; ---------------------------------------------------------------------------
;; Editing

(defn read-edited-file [file var-allowed? opts]
  (check-suffix! file var-allowed?)
  (let [{:keys [text state]} (read-source file)
        [text bom?] (strip-bom text)
        kind (eol-kind text)
        text (if (= :mixed kind)
               (if-let [mode (:eol opts)]
                 (normalize-eol text mode)
                 (fail 1 "mixed line endings; pass --eol keep-majority or normalize"))
               text)
        kind (eol-kind text)]
    {:file file
     :bom? bom?
     :kind kind
     :final-newline? (str/ends-with? text "\n")
     :text (str/replace text "\r\n" "\n")
     :state state}))

(defn parse-source [file text]
  (try
    (parse-all text)
    (catch clojure.lang.ExceptionInfo e
      (let [{:keys [row col msg]} (ex-data e)]
        (fail 1 (str file " does not parse: " (or msg (ex-message e))
                     (when row (str " (line " row ", column " col ")"))))))))

(defn finalize-text [text {:keys [kind bom? final-newline?]}]
  (str (if bom? "\uFEFF" "")
       (restore-eol (settle-final-newline text final-newline?) kind)))

(defn guard-drop! [text span opts]
  (let [counts (count-dropped text (:start span) (:end span))]
    (when (pos? (total-dropped counts))
      (if (:force opts)
        (warn! (str "dropped " (describe-dropped counts) " (--force)"))
        (fail 5 (str "refused: " (describe-dropped counts) " would be dropped"
                     (when-let [[row col] (:first counts)]
                       (str "; first at " (:file opts) ":" row ":" col))
                     "; pass --force to drop them"))))))

(defn edit-and-report [source index span anchor opts parity?]
  (let [text (:text source)
        edited (str (subs text 0 (:start span)) (:text span) (subs text (:end span)))
        edited-doc (parse-source (:file source) edited)
        edited-doc (if-let [feature (:feature opts)]
                     (select-feature edited-doc feature)
                     edited-doc)
        after (if parity? (parity-violations (build-index edited-doc)) [])
        before (if parity?
                 (shift-violations (parity-violations index) text span edited)
                 [])
        added (new-violations before after)]
    (when (seq added)
      (let [{:keys [row col]} (first added)]
        (fail 1 (str "the edit adds a pair-position violation at "
                     (:file source) ":" row ":" col "; nothing was written"))))
    (let [dir (or (some-> (:file source) fs/absolutize fs/parent) (fs/cwd))
          formatted (format-text text edited dir (:no-format opts))]
      (when-let [message (:warning formatted)] (warn! message))
      (when-let [error (:error formatted)]
        (when (System/getenv "CLJ_FORM_DEBUG")
          (doseq [line (:debug error)]
            (binding [*out* *err*] (println line))))
        (fail (:exit error) (:msg error)))
      (let [result (finalize-text (:text formatted) source)
            original (str (if (:bom? source) "\uFEFF" "")
                          (restore-eol text (:kind source)))]
        (log! :formatted (:formatted formatted))
        (if (= result original)
          (do (println "unchanged") 0)
          (let [diff (unified-diff (str (:file source)) original result)]
            (if (:dry-run opts)
              (do (echo! (:file source) anchor)
                  (print-diff! diff)
                  (log! :diff_lines (count diff))
                  (println "dry-run: not written")
                  0)
              (do (write-atomic! (:file source) result (:state source))
                  (echo! (:file source) anchor)
                  (print-diff! diff)
                  (log! :diff_lines (count diff))
                  0))))))))

(defn validate-usage! [command opts]
  (require-address opts)
  (when (some? (:line opts))
    (when-not (pos? (:line opts))
      (usage! "--line needs a positive integer")))
  (case command
    (:replace :insert :append)
    (do (take-value opts :with)
        (when (and (= :insert command)
                   (= (boolean (:before opts)) (boolean (:after opts))))
          (usage! "insert needs exactly one of --before and --after")))
    :remove nil))

(defn execute-edit [file command opts]
  (validate-usage! command opts)
  (let [var-allowed? (boolean (:var opts))
        source (read-edited-file file var-allowed? opts)
        doc (parse-source file (:text source))
        doc (if-let [feature (:feature opts)]
              (select-feature doc feature)
              doc)]
    (when (empty? (significant (n/children doc)))
      (fail 2 (str "no form to edit in " file)))
    (let [index (build-index doc)
          parity? (parity-file? file)
          include-uneval (boolean (:include-uneval opts))
          starts (line-starts (:text source))
          entry (resolve-anchor index doc opts include-uneval file)
          anchor (:node entry)]
      (log! :op (name command))
      (log! :file (str file))
      (log! :address (if (seq (:in opts)) "in" (name (require-address opts))))
      (log! :levels (count (:in opts)))
      (log! :forced (boolean (:force opts)))
      (when parity?
        (doseq [{:keys [row col]} (parity-violations index)]
          (warn! (str "parity: odd number of forms in a pair collection at "
                      file ":" row ":" col))))
      (case command
        :replace
        ;; %0 carries the anchor's text as the file holds it. `--feature`
        ;; filters the tree for addressing, but the payload must not inherit
        ;; that filter: the write would drop the unselected branches of a
        ;; reader conditional inside the anchor.
        (let [anchor-span (node-span starts (:text source) anchor)
              anchor-text (subs (:text source)
                                (:start anchor-span) (:end anchor-span))
              expanded (expand-payload (read-payload opts) anchor-text)
              forms (:forms expanded)]
          (when (> (count forms) 1)
            (fail 1 (str "replace takes exactly one form; the payload has "
                         (count forms))))
          (cond
            (and (:has-placeholder? expanded) (not (:live? expanded)))
            (if (:force opts)
              (warn! "dropped the anchor because the payload had no live %0 (--force)")
              (fail 5 (str "refused: %0 is not live code in the payload"
                           "; the anchor would be dropped"
                           "; put %0 outside a string, comment, or #_"
                           "; pass --force to drop the anchor")))

            (not (:has-placeholder? expanded))
            (guard-drop! (:text source)
                         (node-span starts (:text source) anchor)
                         (assoc opts :file file)))
          (let [dropped (payload-dropped (:text expanded))]
            (when (pos? (total-dropped dropped))
              (warn! (str "dropped " (describe-dropped dropped)
                          " from the payload"))))
          (edit-and-report source index
                           (assoc anchor-span
                                  :text (n/string (first forms)))
                           anchor opts parity?))

        :remove
        (let [c-entry (collection-of entry)]
          (when (and c-entry
                     (pair-collection? (:node c-entry) index)
                     (= :value (pair-side c-entry (direct-child entry c-entry))))
            (fail 5 "refused: remove anchors the key of a pair, not the value; hint: anchor the key"))
          (let [span (removal-span (:text source) doc index entry)]
            (guard-drop! (:text source) span (assoc opts :file file))
            (edit-and-report source index (assoc span :text "") anchor opts parity?)))

        (:insert :append)
        (let [payload (read-payload opts)
              forms (payload-forms payload)
              _ (when (seq (placeholder-tokens forms))
                  (usage! "%0 and %% are only valid in replace"))
              dropped (payload-dropped payload)
              span
              (if (= :append command)
                (do
                  (when-not (collection-entry? anchor)
                    (usage! (str "append needs a collection anchor; "
                                 "address the list, vector, set, or map to extend")))
                  (append-span (:text source) index (entry-by-node index anchor) forms))
                (let [side (cond
                             (:before opts) :before
                             (:after opts) :after
                             :else (usage! "insert needs exactly one of --before and --after"))
                      c-entry (collection-of entry)]
                  (when (and c-entry
                             (pair-collection? (:node c-entry) index))
                    (let [actual (pair-side c-entry (direct-child entry c-entry))
                          wanted (if (= :before side) :key :value)]
                      (when (not= actual wanted)
                        (fail 5 (str "refused: insert --" (name side) " anchors the "
                                     (name actual) " of a pair; hint: anchor the "
                                     (name wanted))))))
                  (insert-span (:text source) index entry forms side)))]
          (when (pos? (total-dropped dropped))
            (warn! (str "dropped " (describe-dropped dropped) " from the payload")))
          (edit-and-report source index span anchor opts parity?))))))

;; ---------------------------------------------------------------------------
;; check

(defn check-file [file opts]
  (check-suffix! file false)
  (try
    (let [{:keys [text]} (read-source file)
          [text _] (strip-bom text)
          kind (eol-kind text)
          text (if (= :mixed kind)
                 (if-let [mode (:eol opts)]
                   (normalize-eol text mode)
                   nil)
                 text)]
      (if (nil? text)
        (do (println (str file ": mixed line endings; pass --eol keep-majority or normalize"))
            {:findings 1 :io? false})
        (let [result (parse-in (str/replace text "\r\n" "\n"))]
          (if-let [{:keys [row col message]} (:error result)]
            (do (println (str file (when row (str ":" row ":" col)) ": " message))
                {:findings 1 :io? false})
            (let [doc (if-let [feature (:feature opts)]
                        (select-feature result feature)
                        result)
                  index (build-index doc)
                  violations (if (parity-file? file)
                               (parity-violations index)
                               [])]
              (if (empty? violations)
                (do (println (str "ok " file))
                    {:findings 0 :io? false})
                (do (doseq [{:keys [row col]} violations]
                      (println (str file ":" row ":" col
                                    ": odd number of forms in a pair collection")))
                    {:findings (count violations) :io? false})))))))
    (catch clojure.lang.ExceptionInfo e
      (let [{:keys [exit message]} (ex-data e)]
        (println (str file ": " (or message (ex-message e))))
        {:findings 1 :io? (= 4 exit)}))))

(defn check-command [files opts]
  (when (empty? files)
    (usage! "check needs at least one file"))
  (doseq [file files] (check-suffix! file false))
  (let [results (mapv #(check-file % opts) files)
        findings (reduce + 0 (map :findings results))
        io? (boolean (some :io? results))]
    (println (str "check: " (count files) " files, " findings " findings"))
    (cond
      io? 4
      (pos? findings) 1
      :else 0)))

;; ---------------------------------------------------------------------------
;; Entry point

(defn dispatch [args]
  (cond
    (empty? args)
    (do
      (binding [*out* *err*] (println synopsis))
      (usage! "no command given"))

    (= "--help" (first args))
    (print-help!)

    (= "--version" (first args))
    (print-version!)

    :else
    (let [command (command-name (first args))]
      (when-not command
        (usage! (str "unknown command: " (first args))))
      (let [{:keys [opts positional]} (parse-args (rest args))]
        (cond
          (:help opts) (print-help!)
          (:version opts) (print-version!)
          :else
          (do
            (check-flags! command opts)
            (case command
              :check (check-command positional opts)
              (do
                (when (not= 1 (count positional))
                  (usage! (str (name command) " needs exactly one file")))
                (execute-edit (first positional) command opts)))))))))

(defn -main [& args]
  (let [start (System/nanoTime)
        args (if (= "--" (first args)) (rest args) args)]
    (reset! log-state {:ambiguous false :forced false :formatted false
                       :diff_lines 0 :levels 0})
    (try
      (let [code (dispatch args)]
        (write-log! code (quot (- (System/nanoTime) start) 1000000))
        code)
      (catch clojure.lang.ExceptionInfo e
        (let [{:keys [exit message hint]} (ex-data e)
              code (or exit 1)
              message (or message (ex-message e))]
          (binding [*out* *err*]
            (println (str "clj-form: " message (when hint (str "; hint: " hint)))))
          (when (= 2 code)
            (log! :ambiguous (str/includes? (str message) "ambiguous")))
          (when (System/getenv "CLJ_FORM_DEBUG")
            (binding [*out* *err*]
              (println (str (.getName (class e)) ": " message)))
            (.printStackTrace e))
          (write-log! code (quot (- (System/nanoTime) start) 1000000))
          code))
      (catch Exception e
        (binding [*out* *err*]
          (println (str "clj-form: internal error: " (ex-message e))))
        (when (System/getenv "CLJ_FORM_DEBUG")
          (.printStackTrace e *err*))
        (write-log! 1 (quot (- (System/nanoTime) start) 1000000))
        1))))

(when (= *file* (System/getProperty "babashka.file"))
  (System/exit (apply -main *command-line-args*)))
