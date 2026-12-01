(ns bench.report.markdown
  "A small, escaping Markdown renderer for untrusted model output.

  It supports the subset the answers use: paragraphs, headings, bullet and
  numbered lists (including nesting), fenced code, inline code, bold and
  italic, links, blockquotes, and simple pipe tables. Anything else is
  escaped text. Images and raw HTML are dropped or escaped, never emitted;
  `javascript:`, `data:`, and `vbscript:` links lose their target."
  (:require [clojure.string :as str]))

(defn escape-html [value]
  (-> (str value)
      (str/replace "&" "&amp;")
      (str/replace "<" "&lt;")
      (str/replace ">" "&gt;")
      (str/replace "\"" "&quot;")
      (str/replace "'" "&#39;")))

(defn- safe-url?
  "A link the report may carry. Only http(s), mailto, and relative targets
  survive; every other scheme, and the three script-capable ones in
  particular, is dropped."
  [url]
  (let [u (str/trim (str url))
        compact (-> u str/lower-case (str/replace #"[\s\u0000-\u001f]" ""))]
    (and (not (str/blank? u))
         (not (re-find #"^(?:javascript|data|vbscript):" compact))
         (or (re-find #"^(?:https?|mailto):" compact)
             (not (re-find #"^[a-z][a-z0-9+.-]*:" compact))))))

(defn- link-end
  "The index of the `)` that closes a link target, respecting nested
  parentheses; nil when the link never closes."
  [s start]
  (loop [i start depth 0]
    (when (< i (count s))
      (let [c (.charAt s i)]
        (cond
          (= c \() (recur (inc i) (inc depth))
          (= c \)) (if (zero? depth) i (recur (inc i) (dec depth)))
          :else (recur (inc i) depth))))))

(defn- parse-link
  "A `[label](url)` starting at i, or nil. The URL ends at the matching `)`;
  nested parentheses belong to the target, and the answers do not use titles."
  [s i]
  (when (= \[ (.charAt s i))
    (when-let [close (str/index-of s "]" (inc i))]
      (when (and (< (inc close) (count s)) (= \( (.charAt s (inc close))))
        (when-let [end (link-end s (+ 2 close))]
          {:label (subs s (inc i) close)
           :url (str/trim (subs s (+ 2 close) end))
           :end (inc end)})))))

(defn- emphasis
  "The inner text and end index of a delimited emphasis span at i."
  [s i delimiter]
  (when (str/starts-with? (subs s i) delimiter)
    (let [start (+ i (count delimiter))
          end (str/index-of s delimiter start)]
      (when (and end (> end start))
        {:inner (subs s start end)
         :end (+ end (count delimiter))}))))

(defn- append-char [^StringBuilder out c]
  (case c
    \& (.append out "&amp;")
    \< (.append out "&lt;")
    \> (.append out "&gt;")
    \" (.append out "&quot;")
    \' (.append out "&#39;")
    (.append out c)))

(defn- inline
  "Inline Markdown to HTML. Every branch either emits generated HTML or
  escapes the source character; no model text reaches the output raw."
  [s]
  (let [n (count s)]
    (loop [i 0 out (StringBuilder.)]
      (if (>= i n)
        (str out)
        (let [c (.charAt s i)
              next-c (when (< (inc i) n) (.charAt s (inc i)))]
          (cond
            (= c \`)
            (if-let [end (str/index-of s "`" (inc i))]
              (do (.append out "<code>")
                  (.append out (escape-html (subs s (inc i) end)))
                  (.append out "</code>")
                  (recur (inc end) out))
              (do (append-char out c) (recur (inc i) out)))

            (and (= c \!) (= next-c \[))
            (if-let [link (parse-link s (inc i))]
              (recur (:end link) out)
              (do (append-char out c) (recur (inc i) out)))

            (= c \[)
            (if-let [link (parse-link s i)]
              (let [label (inline (:label link))]
                (if (safe-url? (:url link))
                  (.append out (str "<a href=\"" (escape-html (:url link)) "\">"
                                    label "</a>"))
                  (.append out label))
                (recur (:end link) out))
              (do (append-char out c) (recur (inc i) out)))

            (str/starts-with? (subs s i) "**")
            (if-let [e (emphasis s i "**")]
              (do (.append out "<strong>")
                  (.append out (inline (:inner e)))
                  (.append out "</strong>")
                  (recur (:end e) out))
              (do (append-char out c) (recur (inc i) out)))

            (str/starts-with? (subs s i) "__")
            (if-let [e (emphasis s i "__")]
              (do (.append out "<strong>")
                  (.append out (inline (:inner e)))
                  (.append out "</strong>")
                  (recur (:end e) out))
              (do (append-char out c) (recur (inc i) out)))

            (= c \*)
            (if-let [e (emphasis s i "*")]
              (do (.append out "<em>")
                  (.append out (inline (:inner e)))
                  (.append out "</em>")
                  (recur (:end e) out))
              (do (append-char out c) (recur (inc i) out)))

            (= c \_)
            (if-let [e (emphasis s i "_")]
              (do (.append out "<em>")
                  (.append out (inline (:inner e)))
                  (.append out "</em>")
                  (recur (:end e) out))
              (do (append-char out c) (recur (inc i) out)))

            :else
            (do (append-char out c) (recur (inc i) out))))))))

(defn- blank-line? [line] (str/blank? line))

(defn- heading-line [line]
  (when-let [[_ hashes text]
             (re-matches #"^\s{0,3}(#{1,6})\s+(.*?)\s*#*\s*$" line)]
    {:level (count hashes) :text text}))

(defn- fence-start [line]
  (when-let [[_ marker lang]
             (re-matches #"^\s*(`{3,}|~{3,})\s*([A-Za-z0-9_+-]*)\s*$" line)]
    {:marker (subs marker 0 1) :length (count marker) :lang lang}))

(defn- closing-fence? [line marker length]
  (let [trimmed (str/trim line)
        c (first marker)]
    (and (>= (count trimmed) length)
         (every? #(= c %) trimmed))))

(defn- quote-line? [line] (boolean (re-find #"^\s{0,3}>\s?" line)))

(defn- strip-quote [line] (str/replace line #"^\s{0,3}>\s?" ""))

(defn- list-item [line]
  (when-let [[_ indent marker text]
             (re-matches #"^(\s*)([-*+]|\d+[.)])\s+(.*)$" line)]
    {:indent (count indent)
     :marker marker
     :text text
     :ordered? (boolean (re-matches #"\d+[.)]" marker))}))

(defn- split-row
  "Split a pipe-table row on unescaped `|`; `\\|` is a literal pipe."
  [line]
  (let [trimmed (str/trim line)
        left (if (and (str/starts-with? trimmed "|")
                      (not (str/starts-with? trimmed "\\|")))
               (subs trimmed 1)
               trimmed)
        s (if (and (str/ends-with? left "|")
                   (not (str/ends-with? left "\\|")))
            (subs left 0 (dec (count left)))
            left)
        n (count s)]
    (loop [i 0 start 0 cells []]
      (if (>= i n)
        (mapv #(str/replace % "\\|" "|") (conj cells (subs s start)))
        (let [c (.charAt s i)]
          (cond
            (and (= c \\) (< (inc i) n) (= (.charAt s (inc i)) \|))
            (recur (+ i 2) start cells)

            (= c \|)
            (recur (inc i) (inc i) (conj cells (subs s start i)))

            :else
            (recur (inc i) start cells)))))))

(defn- table-delimiter? [line]
  (let [cells (map str/trim (split-row line))]
    (and (seq cells)
         (every? #(re-matches #"^:?-{3,}:?$" %) cells))))

(defn- block-start? [line following]
  (or (blank-line? line)
      (heading-line line)
      (fence-start line)
      (quote-line? line)
      (list-item line)
      (and (str/includes? line "|") following (table-delimiter? following))))

(declare parse-blocks)

(defn- tight-item
  "A single paragraph inside a list item loses its <p>, so a bullet list
  reads as a list rather than a stack of paragraphs. When the item continues
  with a nested list, only the first paragraph is unwrapped."
  [body]
  (if (str/starts-with? body "<p>")
    (if-let [end (str/index-of body "</p>")]
      (str (subs body 3 end) (subs body (+ end 4)))
      body)
    body))

(defn- render-list [lines i]
  (let [n (count lines)
        first-item (list-item (nth lines i))
        base (:indent first-item)
        {:keys [end items]}
        (loop [j i items []]
          (if (>= j n)
            {:end j :items items}
            (let [line (nth lines j)
                  item (list-item line)
                  indent (count (re-find #"^\s*" line))]
              (cond
                (and item (= (:indent item) base))
                (recur (inc j) (conj items {:text (:text item) :lines []}))

                (and (seq items) (> indent base) (not (blank-line? line)))
                (recur (inc j)
                       (update-in items [(dec (count items)) :lines]
                                  conj (subs line base)))

                :else {:end j :items items}))))
        tag (if (:ordered? first-item) "ol" "ul")
        lis (for [{:keys [text lines]} items]
              (str "<li>" (tight-item (parse-blocks (into [text] lines))) "</li>"))]
    {:end end
     :html (str "<" tag ">" (str/join "" lis) "</" tag ">")}))

(defn- render-table [lines i]
  (let [n (count lines)
        header (split-row (nth lines i))
        end (loop [j (+ i 2)]
              (if (and (< j n)
                       (not (blank-line? (nth lines j)))
                       (str/includes? (nth lines j) "|"))
                (recur (inc j))
                j))
        rows (map split-row (subvec lines (+ i 2) end))
        row (fn [tag cells]
              (str "<tr>"
                   (apply str (for [cell cells]
                                (str "<" tag ">" (inline (str/trim cell))
                                     "</" tag ">")))
                   "</tr>"))]
    {:end end
     :html (str "<table><thead>" (row "th" header) "</thead><tbody>"
                (apply str (map #(row "td" %) rows))
                "</tbody></table>")}))

(defn- parse-blocks [lines]
  (let [lines (vec lines)
        n (count lines)]
    (loop [i 0 out []]
      (if (>= i n)
        (str/join "\n" out)
        (let [line (nth lines i)]
          (cond
            (blank-line? line)
            (recur (inc i) out)

            (heading-line line)
            (let [{:keys [level text]} (heading-line line)]
              (recur (inc i)
                     (conj out (str "<h" level ">" (inline text) "</h" level ">"))))

            (fence-start line)
            (let [{:keys [marker length lang]} (fence-start line)
                  end (loop [j (inc i)]
                        (if (>= j n)
                          n
                          (if (closing-fence? (nth lines j) marker length)
                            j
                            (recur (inc j)))))
                  code (str/join "\n" (subvec lines (inc i) end))
                  class (when (seq lang)
                          (str " class=\"language-" (escape-html lang) "\""))]
              (recur (min (inc end) n)
                     (conj out (str "<pre><code" class ">" (escape-html code)
                                    "</code></pre>"))))

            (quote-line? line)
            (let [end (loop [j i]
                        (if (and (< j n) (quote-line? (nth lines j)))
                          (recur (inc j))
                          j))
                  inner (map strip-quote (subvec lines i end))]
              (recur end
                     (conj out (str "<blockquote>" (parse-blocks inner)
                                    "</blockquote>"))))

            (list-item line)
            (let [{:keys [end html]} (render-list lines i)]
              (recur end (conj out html)))

            (and (str/includes? line "|")
                 (< (inc i) n)
                 (table-delimiter? (nth lines (inc i))))
            (let [{:keys [end html]} (render-table lines i)]
              (recur end (conj out html)))

            :else
            (let [end (loop [j i]
                        (if (or (>= j n)
                                (and (> j i)
                                     (block-start? (nth lines j)
                                                   (when (< (inc j) n)
                                                     (nth lines (inc j))))))
                          j
                          (recur (inc j))))
                  text (str/join " " (subvec lines i end))]
              (recur end (conj out (str "<p>" (inline text) "</p>"))))))))))

(defn inline->html
  "Render one line of inline Markdown, for a note that is a sentence rather
  than a block."
  [text]
  (inline (str text)))

(defn ->html
  "Render an answer or prompt. Empty input is empty output."
  [text]
  (if (str/blank? (str text))
    ""
    (parse-blocks (str/split-lines (str text)))))
