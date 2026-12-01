(ns bench.report-markdown-test
  (:require [bench.report.markdown :as md]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]))

(deftest empty-input-is-empty
  (is (= "" (md/->html nil)))
  (is (= "" (md/->html "")))
  (is (= "" (md/->html "  \n\n"))))

(deftest paragraphs-headings-and-inline-markup
  (let [html (md/->html "# Title\n\nA **bold** and *italic* `code`.")]
    (is (str/includes? html "<h1>Title</h1>"))
    (is (str/includes? html "<strong>bold</strong>"))
    (is (str/includes? html "<em>italic</em>"))
    (is (str/includes? html "<code>code</code>"))))

(deftest code-fences-keep-html-escaped
  (let [html (md/->html "```clojure\n(println \"<script>\")\n```")]
    (is (str/includes? html "<pre><code class=\"language-clojure\">"))
    (is (str/includes? html "&lt;script&gt;"))
    (is (not (str/includes? html "<script>")))))

(deftest pipe-tables-render
  (let [html (md/->html "| a | b |\n| --- | --- |\n| 1 | 2 |")]
    (is (str/includes? html "<table>"))
    (is (str/includes? html "<th>a</th>"))
    (is (str/includes? html "<td>2</td>"))))

(deftest an-escaped-pipe-stays-in-one-cell
  (let [html (md/->html "| a | b |\n| --- | --- |\n| x \\| y | z |")]
    (is (str/includes? html "<td>x | y</td>"))
    (is (str/includes? html "<td>z</td>"))))

(deftest nested-bullet-lists-render
  (let [html (md/->html "- one\n  - two\n- three")]
    (is (str/includes? html "<ul><li>one"))
    (is (str/includes? html "<ul><li>two</li></ul>"))
    (is (str/includes? html "<li>three</li></ul>"))))

(deftest numbered-lists-render
  (is (str/includes? (md/->html "1. one\n2. two") "<ol><li>one</li><li>two</li></ol>")))

(deftest blockquotes-render
  (is (str/includes? (md/->html "> quoted") "<blockquote><p>quoted</p></blockquote>")))

(deftest dangerous-links-lose-their-target
  (let [html (md/->html "[click](javascript:alert(1)) [data](data:text/html,x)")]
    (is (not (str/includes? html "javascript:")))
    (is (not (str/includes? html "data:")))
    (is (str/includes? html "click"))
    (is (str/includes? html "data"))))

(deftest safe-links-render
  (is (str/includes? (md/->html "[docs](https://example.com/x)")
                     "<a href=\"https://example.com/x\">docs</a>")))

(deftest a-link-target-may-contain-parentheses
  (is (str/includes? (md/->html "[docs](https://example.com/a_(b))")
                     "<a href=\"https://example.com/a_(b)\">docs</a>")))

(deftest images-are-dropped
  (let [html (md/->html "before ![alt](https://example.com/x.png) after")]
    (is (not (str/includes? html "<img")))
    (is (str/includes? html "before"))
    (is (str/includes? html "after"))))

(deftest raw-html-is-text
  (let [html (md/->html "<script>alert(1)</script> <b>bold</b>")]
    (is (str/includes? html "&lt;script&gt;alert(1)&lt;/script&gt;"))
    (is (str/includes? html "&lt;b&gt;bold&lt;/b&gt;"))
    (is (not (str/includes? html "<b>bold</b>")))))

(deftest inline-rendering-for-a-reading-note
  (is (= "Use <code>:keys!</code> on 1.13."
         (md/inline->html "Use `:keys!` on 1.13."))))
