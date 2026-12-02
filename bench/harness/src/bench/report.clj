(ns bench.report
  "Aggregate the runs under a results directory into summary.json and a
  report tree: index.html, index.md, and skills/<skill>.html. The report
  groups every run by skill then task, shows whether the agent read SKILL.md,
  what it answered, and which checks it missed. Several results directories
  combine into one root: the combined pages sit in the parent of the per-model
  directories, and each model keeps its own copy under its directory."
  (:require [babashka.fs :as fs]
            [bench.case :as case*]
            [bench.report.html :as html]
            [bench.report.markdown]
            [bench.report.model :as model]
            [bench.util :as u]
            [clojure.string :as str]))

;; --- collection ---------------------------------------------------------

(defn- run-attempts
  "One entry per run under runs/<case>/<version>/<condition>/<n>; anything
  else in a condition directory is not a run and is skipped."
  [results-dir]
  (let [runs (fs/path results-dir "runs")]
    (if-not (fs/exists? runs)
      []
      (for [case-dir (sort-by fs/file-name (filter fs/directory? (fs/list-dir runs)))
            version-dir (sort-by str (filter fs/directory? (fs/list-dir case-dir)))
            cond-dir (sort-by str (filter fs/directory? (fs/list-dir version-dir)))
            entry (sort-by fs/file-name (filter fs/directory? (fs/list-dir cond-dir)))
            :let [name (str (fs/file-name entry))]
            :when (re-matches #"\d+" name)
            :let [score-file (fs/path entry "score.json")
                  answer-file (fs/path entry "answer.md")
                  diff-file (fs/path entry "diff.patch")]]
        {:case (str (fs/file-name case-dir))
         :version (str (fs/file-name version-dir))
         :condition (str (fs/file-name cond-dir))
         :run (Integer/parseInt name)
         :score (when (fs/exists? score-file) (u/json-read score-file))
         :answer (when (fs/exists? answer-file) (slurp (str answer-file)))
         :diff (when (fs/exists? diff-file) (slurp (str diff-file)))}))))

(defn collect
  "Every run under the results directory, annotated with its checks and
  claim. The arm is added when the case definitions are known."
  [results-dir]
  (mapv model/evaluate (run-attempts results-dir)))

;; --- summary.json -------------------------------------------------------

(defn- behavior-pass? [score]
  (when (some? (:behavior score))
    (boolean (and (seq (:behavior score)) (every? :pass (:behavior score))))))

(defn- answer-pass? [score]
  (boolean (get-in score [:answer :pass])))

(defn- files-ok? [score]
  (and (seq (:files score)) (every? :identical (vals (:files score)))))

(defn summarize
  "One summary entry per cell: attempts, completed runs, claim passes,
  behavior passes, timeouts, per-rule counts over completed runs, and whether
  the skill was loaded. A timed-out run still has a read event, so the
  skill-loaded count covers every attempt; the evidence counts only completed
  runs. `:claim-passes` requires a completed run and every check the case
  defines; `:claim-assessed` counts runs that carry at least one check."
  [collected]
  (->> collected
       (group-by (juxt :case :version :condition))
       (sort-by key)
       (mapv (fn [[[case-name version-name condition-name] rs]]
               (let [scores (keep :score rs)
                     completed (filter #(= "completed" (:outcome %)) scores)
                     has-behavior? (some (comp some? :behavior) completed)
                     has-answer? (some (comp some? :answer) completed)
                     has-files? (some (comp seq :files) completed)
                     has-loaded? (or (some #(contains? % :skill-loaded) scores)
                                     (some (comp some? :condition) scores))
                     use-rules (distinct (mapcat #(keys (get-in % [:code :use])) completed))
                     avoid-rules (distinct (mapcat #(keys (get-in % [:code :avoid])) completed))]
                 {:case case-name
                  :version version-name
                  :condition condition-name
                  :mode (some :mode scores)
                  :runs (count rs)
                  :completed (count completed)
                  :claim-passes (count (filter #(true? (:claim %)) rs))
                  :claim-assessed (count (filter #(seq (:checks %)) rs))
                  :behavior-passes (when has-behavior?
                                     (count (filter behavior-pass? completed)))
                  :timeouts (count (filter #(= "timeout" (:outcome %)) scores))
                  :errors (count (filter #(= "error" (:outcome %)) scores))
                  :skill-loaded (when has-loaded?
                                  (count (filter :skill-loaded scores)))
                  :answer-passes (when has-answer?
                                   (count (filter answer-pass? completed)))
                  :files-ok (when has-files?
                              (count (filter files-ok? completed)))
                  :code {:use (into {} (for [re use-rules]
                                         [re {:used (count (filter #(= "used" (get-in % [:code :use re :status])) completed))
                                              :illegal (count (filter #(= "illegal" (get-in % [:code :use re :status])) completed))
                                              :unused (count (filter #(= "unused" (get-in % [:code :use re :status])) completed))
                                              :met (count (filter #(model/gate-rule-met?
                                                                    (:version %)
                                                                    (get-in % [:code :use re]))
                                                                  completed))}]))
                         :avoid (into {} (for [re avoid-rules]
                                           [re {:violated (count (filter #(get-in % [:code :avoid re :violated]) completed))}]))}})))))

;; --- case and model loading --------------------------------------------

(defn- case-defs-of
  "The loaded scenarios keyed by case name: claim text, condition order,
  rules, and the optional reading."
  [root]
  (when (fs/exists? (u/scenarios-dir root))
    (->> (case*/load-all root) :cases (map (fn [c] [(:name c) c])) (into {}))))

(defn- dir-meta [dir]
  (let [f (fs/path dir "meta.json")]
    (when (fs/exists? f) (u/json-read f))))

(defn- label-of
  "The model a results directory measures; the directory name when meta.json
  is missing."
  [dir meta*]
  (or (:model meta*) (str (fs/file-name (fs/normalize (str dir))))))

(defn- repo-web-url
  "The origin remote as an https URL, or nil. A public report links here
  instead of a local path, because the published tree holds no source files."
  [root]
  (let [r (u/run-cmd ["git" "remote" "get-url" "origin"] {:dir root})]
    (when (zero? (:exit r))
      (let [url (str/trim (:out r ""))]
        (when (seq url)
          (-> url
              (str/replace #"^git@([^:]+):" "https://$1/")
              (str/replace #"^ssh://git@([^/]+)/" "https://$1/")
              (str/replace #"^(https?)://[^@/]+@" "$1://")
              (str/replace #"\.git$" "")
              (str/replace #"/+$" "")))))))

(defn- repo-slug [url]
  (when url
    (->> (str/split url #"/")
         (remove str/blank?)
         (take-last 2)
         (str/join "/"))))

(defn- package-version
  "The version in apm.yml, so a public install line can pin the release the
  report describes."
  [root]
  (let [f (fs/path root "apm.yml")]
    (when (fs/exists? f)
      (some-> (re-find #"(?m)^version:\s*(\S+)" (slurp (str f)))
              second))))

(defn- public-ctx
  "Public rendering needs the repository URL for links that are valid on a
  Pages site. A caller may override it; otherwise the origin remote supplies
  it, and a missing remote simply drops the links."
  [root ctx]
  (if (:public? ctx)
    (let [url (or (:repo-url ctx) (repo-web-url root))]
      (merge ctx {:public? true
                  :repo-url url
                  :repo-slug (repo-slug url)}))
    ctx))

(defn- skill-description [root skill]
  (let [f (fs/path (u/skill-dir root skill) "SKILL.md")]
    (when (fs/exists? f)
      (some-> (re-find #"(?m)^description:\s*(.+)$" (slurp (str f)))
              second
              str/trim
              (str/replace #"^[\"']|[\"']$" "")))))

(defn- model-of
  "One results directory as a model: its meta, label, and runs. The slug is
  the directory name in a combined report and the label in a single-model
  report."
  [dir cases slug runs]
  (let [meta* (dir-meta dir)
        label (label-of dir meta*)]
    {:slug slug
     :label label
     :dir dir
     :meta meta*
     :runs (mapv (fn [run]
                   (let [case-def (get cases (:case run))
                         condition (case*/condition-by-name case-def (:condition run))]
                     (assoc run
                            :model label
                            :model-slug slug
                            :model-label label
                            :results-dir dir
                            :case-def case-def
                            :arm (model/arm-kind condition))))
                 runs)}))

(defn- site-for
  [root base cases models combined? ctx]
  (let [runs (vec (mapcat :runs models))
        ordered-cases (vec (sort-by (juxt :skill :name) (vals cases)))
        skills (->> runs (keep #(get-in % [:case-def :skill])) distinct sort vec)
        descriptions (into {} (for [skill skills]
                                [skill (or (skill-description root skill) "")]))]
    (merge {:root root
            :base base
            :combined? combined?
            :public? (true? (:public? ctx))
            :repo-url (:repo-url ctx)
            :repo-slug (:repo-slug ctx)
            :package-version (or (:package-version ctx) (package-version root))
            :combined-dir (:combined-dir ctx)
            :links? (if (contains? ctx :links?) (:links? ctx) true)
            :models (mapv #(dissoc % :runs) models)
            :runs runs
            :cases cases
            :ordered-cases ordered-cases
            :skills skills
            :descriptions descriptions}
           (select-keys ctx [:cases]))))

;; --- compact Markdown ---------------------------------------------------

(defn- md-link [site target label]
  (if (:links? site)
    (str "[" label "](" (html/url-path (fs/relativize (fs/absolutize (:base site)) (fs/absolutize target))) ")")
    label))

(defn- public? [site] (true? (:public? site)))

(defn- md-claim
  "The verdict word the ledger and the compact run lines share."
  [run]
  (case (get-in run [:score :outcome])
    "completed" (cond
                  (true? (:claim run)) "PASS"
                  (false? (:claim run)) "FAIL"
                  :else "—")
    "timeout" "TIMEOUT"
    "error" "ERROR"
    "?"))

(defn- md-diff
  "A diff as changed files and line counts, or nil when the run changed
  nothing."
  [run]
  (when-let [{:keys [files added removed]} (model/diff-stats (:diff run))]
    (str (count files) " file" (when (not= 1 (count files)) "s")
         ", +" added " −" removed)))

(defn- md-cell [value]
  (-> (str (or value "—"))
      (str/replace "|" "\\|")
      (str/replace #"\s+" " ")
      str/trim))

(defn- md-rate [claims n]
  (if (zero? n)
    "—"
    (str (model/frac claims n) " (" (model/fmt-pct claims n) ")")))

(defn- md-check-rate [arm-stats]
  (if (and arm-stats (pos? (:n arm-stats)))
    (md-rate (:pass arm-stats) (:n arm-stats))
    "—"))

(defn- md-verdict-label [runs]
  (let [v (model/verdict runs)]
    (str (:label v) (when (:provisional? v) " (provisional)"))))

(defn- versions-of [case-def runs]
  (let [declared (vec (or (seq (:versions case-def)) ["default"]))
        extra (->> runs
                   (map #(or (:version %) "default"))
                   distinct
                   (remove (set declared))
                   sort)]
    (vec (concat declared extra))))

(defn- md-gate-cell
  "One arm's gate counts, self-describing: `N used`, `N below gate`, or an em
  dash when the arm never touched the form."
  [arm]
  (let [parts (->> [(when (pos? (:used arm)) (str (:used arm) " used"))
                    (when (pos? (:illegal arm)) (str (:illegal arm) " below gate"))]
                   (remove nil?))]
    (if (seq parts) (str/join " · " parts) "—")))

(defn- md-gate-table [case-def runs]
  (let [rows (->> (model/gate-stats runs case-def (versions-of case-def runs))
                  (remove (fn [{:keys [control auto forced]}]
                            (every? (fn [arm]
                                      (and (zero? (:used arm))
                                           (zero? (:illegal arm))))
                                    [control auto forced]))))]
    (when (seq rows)
      (str "Gate by version:\n\n"
           "used = the form appears; below gate = it appears on a version "
           "older than the rule allows.\n\n"
           "| rule | version | no skill | with skill | with prompt |\n"
           "| --- | --- | --- | --- | --- |\n"
           (apply str
                  (for [{:keys [rule version control auto forced]} rows]
                    (str "| " (md-cell rule) " | " (md-cell version) " | "
                         (md-gate-cell control) " | " (md-gate-cell auto)
                         " | " (md-gate-cell forced) " |\n")))))))

(defn- model-name [model]
  (let [label (str (or (:label model) (:slug model) "?"))]
    (if-let [i (str/last-index-of label "/")]
      (subs label (inc i))
      label)))

(defn- md-signed [s]
  (when s (if (str/starts-with? s "-") s (str "+" s))))

(defn- skill-finding-table [site]
  (let [split? (model/loaded-split? (:runs site))]
    (str "| skill | model | verdict | skill loaded | with skill |"
         (when split? " passed when loaded |")
         " no skill | with prompt |\n"
         "| --- | --- | --- | --- | --- |"
         (when split? " --- |")
         " --- | --- |\n"
         (apply str
                (for [skill (:skills site)
                      model (:models site)
                      :let [runs (filter #(and (= skill (get-in % [:case-def :skill]))
                                               (= (:slug model) (:model-slug %)))
                                         (:runs site))]
                      :when (seq runs)
                      :let [auto (model/stats (model/by-arm runs :auto))
                            control (model/stats (model/by-arm runs :control))
                            forced (model/stats (model/by-arm runs :forced))
                            loaded (model/frac (:loaded auto) (:n auto))
                            auto-pass (md-rate (:claims auto) (:n auto))
                            loaded-pass (md-rate (:loaded-claims auto) (:loaded auto))
                            control-pass (md-rate (:claims control) (:n control))
                            forced-pass (md-rate (:claims forced) (:n forced))
                            verdict (md-verdict-label runs)]]
                  (str "| " (md-cell skill) " | " (md-cell (model-name model)) " | "
                       (md-cell verdict) " | "
                       loaded " | " auto-pass " | "
                       (when split? (str loaded-pass " | "))
                       control-pass " | " forced-pass " |\n"))))))

(defn- md-check-table [runs]
  (let [stats (model/check-stats runs)
        split? (model/loaded-split? runs)]
    (when (seq stats)
      (str "Check pass rate:\n\n"
           "| check | no skill | with skill |"
           (when split? " passed when loaded |")
           " with prompt |\n"
           "| --- | --- | --- |"
           (when split? " --- |")
           " --- |\n"
           (apply str
                  (for [k model/check-order
                        :let [row (get stats k)]
                        :when row]
                    (str "| " (model/check-label k)
                         " | " (md-check-rate (get row :control))
                         " | " (md-check-rate (get row :auto))
                         " | "
                         (when split?
                           (str (md-check-rate (get row :loaded)) " | "))
                         (md-check-rate (get row :forced))
                         " |\n")))))))

(defn- run-dir [run]
  (fs/path (:results-dir run) "runs" (:case run)
           (or (:version run) "default") (:condition run) (str (:run run))))

(defn- md-run
  ([site run] (md-run site run (model/arm-label (:arm run))))
  ([site run label]
   (let [base (:base site)
         outcome (get-in run [:score :outcome])
         verdict (md-claim run)
         failed (when (seq (:failed run))
                  (str " — missed " (str/join ", " (map name (:failed run)))))
         diff (md-diff run)]
     (if (public? site)
       (str "**" label "** (run " (:run run) ", "
            (or (:version run) "default") "): " verdict failed
            (when diff (str " — " diff)))
       (let [excerpt (cond
                       (= "timeout" outcome) "no answer"
                       (= "error" outcome) "no answer"
                       (not (str/blank? (str (:answer run))))
                       (model/excerpt (:answer run))
                       :else "—")
             artifacts (if (:links? site)
                         (str " ([answer](" (html/url-path (fs/relativize (fs/absolutize base) (fs/absolutize (fs/path (run-dir run) "answer.md"))))
                              "), [score](" (html/url-path (fs/relativize (fs/absolutize base) (fs/absolutize (fs/path (run-dir run) "score.json")))) "))")
                         "")]
         (str "**" label "** (run " (:run run) ", "
              (or (:version run) "default") "): " verdict failed " — " excerpt artifacts))))))

(defn- md-representatives [site models case-def runs]
  (->> (for [m models
             :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)
                   reps (model/representatives mrs case-def)
                   mname (model-name m)]]
         (keep (fn [[k label]]
                 (when-let [r (get reps k)]
                   (md-run site r (str mname " \u00b7 " label))))
               [[:control "No skill"]
                [:auto-unloaded "With skill, not read"]
                [:auto-loaded "With skill, read"]
                [:forced "With prompt"]]))
       (apply concat)
       (str/join "\n\n")))

(defn- md-task [site case-def]
  (let [runs (filter #(= (:name case-def) (:case %)) (:runs site))
        models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))
        split? (model/loaded-split? runs)]
    (when (seq runs)
      (->> [(str "### " (:name case-def)
                 "\n\nClaim: " (:claim case-def)
                 "\n\nReading: " (or (:reading case-def) "the checks the task defines"))
            (str "| model | verdict | skill load | with skill |"
                 (when split? " passed when loaded |")
                 " no skill | with prompt |\n"
                 "| --- | --- | --- | --- |"
                 (when split? " --- |")
                 " --- | --- |\n"
                 (apply str
                        (for [m models
                              :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)
                                    auto (model/stats (model/by-arm mrs :auto))
                                    control (model/stats (model/by-arm mrs :control))
                                    forced (model/stats (model/by-arm mrs :forced))
                                    loaded (model/frac (:loaded auto) (:n auto))
                                    control-cell (md-rate (:claims control) (:n control))
                                    auto-cell (md-rate (:claims auto) (:n auto))
                                    loaded-cell (md-rate (:loaded-claims auto) (:loaded auto))
                                    forced-cell (md-rate (:claims forced) (:n forced))
                                    verdict (md-verdict-label mrs)]]
                          (str "| " (md-cell (model-name m)) " | " (md-cell verdict) " | "
                               loaded " | " auto-cell " | "
                               (when split? (str loaded-cell " | "))
                               control-cell " | " forced-cell " |\n"))))
            (md-check-table runs)
            (md-gate-table case-def runs)
            (md-representatives site models case-def runs)]
           (remove str/blank?)
           (map str/trimr)
           (str/join "\n\n")))))

(defn render-md
  "The compact Markdown summary at a report root. Same representative runs
  as the HTML; not a dump of every answer. In public mode it carries no
  answer text and no links to run artifacts."
  [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        paired (model/paired (:runs site))
        combined? (:combined? site)
        head (str "# Skill benchmark\n\n"
                  (when (public? site)
                    (str "Public report: counts, verdicts, and fixture diffs only. "
                         "Raw model messages, transcripts, and event logs are not "
                         "published.\n\n"))
                  (when-not combined?
                    (str (when (:combined-dir site)
                           (str "Combined: "
                                (md-link site (fs/path (:combined-dir site) "index.md")
                                         "index.md")
                                " / "
                                (md-link site (fs/path (:combined-dir site) "index.html")
                                         "index.html")
                                "\n\n"))
                         "Model: " (model-name (first (:models site))) "\n\n"))
                  (when combined?
                    (if (public? site)
                      (str "Models: "
                           (str/join ", " (map model-name (:models site)))
                           "\n\n")
                      (str "Model reports: "
                           (str/join " · "
                                     (for [m (:models site)]
                                       (str (md-link site (fs/path (:dir m) "index.md")
                                                     (model-name m)) " / "
                                            (md-link site (fs/path (:dir m) "index.html") "HTML"))))
                           "\n\n")))
                  "Finding: with the skill the agent passed " (model/frac (:claims auto) (:n auto))
                  " (" (model/fmt-pct (:claims auto) (:n auto))
                  "); without it " (model/frac (:claims control) (:n control))
                  " (" (model/fmt-pct (:claims control) (:n control)) "). "
                  (if (pos? (:cells paired))
                    (str "Loaded beat no skill in " (:wins paired) " of "
                         (:cells paired) " matched cells (" (:ties paired) " "
                         (if (= 1 (:ties paired)) "tie" "ties") ", "
                         (:losses paired) " "
                         (if (= 1 (:losses paired)) "loss" "losses") ").\n\n")
                    "No matched cell has both a loaded and a no-skill run.\n\n")
                  (skill-finding-table site))]
    (str (str/trimr head) "\n\n"
         (str/join "\n\n"
                   (for [skill (:skills site)
                         :let [skill-runs (filter #(= skill (get-in % [:case-def :skill]))
                                                  (:runs site))
                               effect (model/effect skill-runs)
                               verdict (model/verdict skill-runs)
                               section (str "## " skill "\n\n"
                                            "Verdict: **" (:label verdict) "**."
                                            (when (:provisional? verdict)
                                              " Provisional: fewer than three runs per compared arm.")
                                            " " (:detail verdict) " "
                                            "Skill loaded " (model/frac (:loaded effect) (:auto effect))
                                            "; loaded passed " (model/frac (:loaded-claims effect) (:loaded effect))
                                            " vs no skill " (model/frac (:control-claims effect) (:control effect))
                                            (when-let [d (:delta effect)]
                                              (str " (" (md-signed d) " pts)"))
                                            ".\n\n"
                                            "Full page: "
                                            (md-link site (fs/path (:base site) "skills" (str skill ".html"))
                                                     (str "skills/" skill ".html"))
                                            "\n\n"
                                            (str/join "\n\n"
                                                      (keep (fn [case-def]
                                                              (when (= skill (:skill case-def))
                                                                (md-task site case-def)))
                                                            (:ordered-cases site))))]]
                     (str/trimr section)))
         "\n\nFull report: " (md-link site (fs/path (:base site) "index.html") "index.html")
         "\n")))

;; --- writing ------------------------------------------------------------

(defn- clean-site!
  "Remove the previous report pages, including the names older versions
  wrote, but never runs, meta.json, or summary.json. A renamed or removed
  skill must not leave a stale page, and a published report root must not
  keep a stale combined.md or report.md next to index.html."
  [base]
  (fs/create-dirs base)
  (doseq [name ["index.html" "index.md" "combined.html" "combined.md"
                "report.html" "report.md"]]
    (when (fs/exists? (fs/path base name))
      (fs/delete (fs/path base name))))
  (when (fs/exists? (fs/path base "skills"))
    (fs/delete-tree (fs/path base "skills"))))

(defn- write-site! [site]
  (let [base (:base site)]
    (clean-site! base)
    (spit (str (fs/path base "index.html")) (html/render-overview site))
    (spit (str (fs/path base "index.md")) (render-md site))
    (fs/create-dirs (fs/path base "skills"))
    (doseq [skill (:skills site)]
      (spit (str (fs/path base "skills" (str skill ".html")))
            (html/render-skill site skill)))
    (str (fs/path base "index.html"))))

(defn write!
  "Regenerate summary.json, index.html, index.md, and skills/ under the
  results directory; returns the index path. ctx may carry :links?,
  :combined-dir, :cases, and a logical :base for a report rendered somewhere
  else (the canned golden)."
  ([root results-dir] (write! root results-dir nil))
  ([root results-dir ctx]
   (let [ctx (merge {:root root :base results-dir :links? true} ctx)
         collected (collect results-dir)
         cases (or (:cases ctx) (case-defs-of root))]
     (when (empty? collected)
       (binding [*out* *err*]
         (println "bench:report: no runs under" (str results-dir)
                  "; run mise run bench:run first"))
       (System/exit 1))
     (let [meta* (dir-meta results-dir)
           slug (or (:model meta*)
                    (str (fs/file-name (fs/normalize (str results-dir)))))
           model (model-of results-dir cases slug collected)
           site (site-for root results-dir cases [model] false ctx)]
       (u/json-write (fs/path results-dir "summary.json")
                     {:cells (summarize collected)})
       (write-site! site)))))

(defn- combined-target
  "Where the combined report root belongs: the default results directory
  when it is the only one, otherwise the parent all directories share."
  [root dirs]
  (let [default (u/results-dir root)]
    (cond
      (and (= 1 (count dirs)) (= (str (first dirs)) (str default))) (first dirs)
      (and (seq dirs) (apply = (map #(str (fs/parent %)) dirs))) (fs/parent (first dirs))
      (and (seq dirs) (every? #(str/starts-with? (str %) (str default)) dirs)) default
      :else nil)))

(defn refresh!
  "Regenerate each per-model report so its links point at the combined root."
  [root dirs combined-dir cases]
  (doseq [dir dirs
          :when (and (not= (str dir) (str combined-dir))
                     (fs/exists? (fs/path dir "runs")))]
    (write! root dir {:combined-dir combined-dir :cases cases})))

(defn write-combined!
  "Write the combined report for dirs to target/index.html, target/index.md,
  and target/skills/, then refresh each per-model report so its links point
  back. Returns the combined index path."
  ([root dirs target] (write-combined! root dirs target (case-defs-of root)))
  ([root dirs target cases] (write-combined! root dirs target cases nil))
  ([root dirs target cases ctx]
   (let [ctx (merge {:root root :base target :links? true} ctx)
         models (->> dirs
                     (map (fn [dir]
                            (model-of dir cases
                                      (str (fs/file-name (fs/normalize (str dir))))
                                      (collect dir))))
                     (filter #(seq (:runs %)))
                     vec)
         _ (when (empty? models)
             (binding [*out* *err*]
               (println "bench:report: no runs under"
                        (str/join ", " (map str dirs))))
             (System/exit 1))
         site (site-for root target cases models true ctx)
         index (write-site! site)]
     (when (and (:links? ctx) (not (false? (:refresh? ctx))))
       (refresh! root (mapv :dir models) target cases))
     index)))

(def ^:private public-entries
  "Entries a public report root may already hold. A `.nojekyll` or `CNAME`
  belongs to Pages; everything else a report owns is overwritten."
  #{"index.html" "index.md" "skills" "summary.json" ".nojekyll" "CNAME"})

(defn public-target-error
  "A public report is committed and served from a Pages root. Refuse a target
  that would overwrite something else: the repository root, a results
  directory, a file, or a non-empty directory that is not a previous report."
  [root dirs target]
  (let [target (fs/absolutize target)
        root (fs/absolutize root)
        dirs (map fs/absolutize dirs)
        entries (when (fs/exists? target)
                  (map #(str (fs/file-name %)) (fs/list-dir target)))]
    (cond
      (= (str target) (str root))
      "refusing to write the public report over the repository root"

      (some #(= (str %) (str target)) dirs)
      "the public target is one of the results directories"

      (fs/exists? (fs/path target "runs"))
      "refusing to write the public report over a results directory"

      (and (fs/exists? target) (not (fs/directory? target)))
      "the public target is a file"

      (and (seq entries) (not (every? public-entries entries)))
      "the public target is a non-empty directory that is not a report"

      :else nil)))

(defn write-public!
  "Render the publication-safe report for dirs into target: index.html,
  index.md, skills/<skill>.html, and summary.json. The public pages carry
  counts, verdicts, and fixture diffs; answers, transcripts, events, score
  files, and the run tree are not copied. Returns the index path."
  ([root dirs target] (write-public! root dirs target (case-defs-of root)))
  ([root dirs target cases] (write-public! root dirs target cases nil))
  ([root dirs target cases ctx]
   (when-let [err (public-target-error root dirs target)]
     (binding [*out* *err*]
       (println "bench:report:" err ":" (str target)))
     (System/exit 2))
   (let [cases (or cases (case-defs-of root))
         ctx (public-ctx root (merge {:root root :base target :links? true
                                      :public? true :refresh? false}
                                     ctx))
         index (write-combined! root dirs target cases ctx)
         models (->> dirs
                     (map (fn [dir]
                            (model-of dir cases
                                      (str (fs/file-name (fs/normalize (str dir))))
                                      (collect dir))))
                     (filter #(seq (:runs %)))
                     vec)]
     (u/json-write (fs/path target "summary.json")
                   {:public true
                    :at (or (:at ctx)
                            (->> models (keep #(get-in % [:meta :at])) sort last))
                    :models (mapv (fn [m] {:label (:label m) :slug (:slug m)}) models)
                    :cells (vec (mapcat (fn [m]
                                          (map #(assoc % :model (:label m))
                                               (summarize (:runs m))))
                                        models))})
     index)))

(defn expand-dirs
  "Expand each path: a results directory stays, a parent directory contributes
  its per-model results directories, and a path with no runs expands to
  nothing."
  [dirs]
  (vec
   (mapcat (fn [dir]
             (cond
               (fs/exists? (fs/path dir "runs")) [dir]
               (fs/directory? dir) (->> (fs/list-dir dir)
                                        (filter fs/directory?)
                                        (filter #(fs/exists? (fs/path % "runs")))
                                        (sort-by str))
               :else []))
           dirs)))

(defn- default-dirs
  "bench/results itself, or its per-model subdirectories when a run used
  --out: `mise run bench:report` then shows every model."
  [root]
  (let [d (u/results-dir root)]
    (if (fs/exists? d) (expand-dirs [d]) [])))

(def ^:private report-usage
  "usage: mise run bench:report -- [--merge] [--public DIR] [results-dir...]

  Writes index.html and index.md at each report root, plus skills/<skill>.html.
  --merge combines the given directories (or every --out directory under
  bench/results) even when only one carries runs, and writes the combined
  report in their parent; each model keeps its own index.* and skill pages.
  --public DIR writes a publication-safe tree there: counts, verdicts, and
  fixture diffs only, with no answers, transcripts, or run artifacts.
  `mise run bench:publish` writes docs/ for GitHub Pages.")

(defn- parse-report-args [args]
  (loop [args args merge? false public nil paths []]
    (if (empty? args)
      (cond-> {:merge? merge? :paths paths}
        public (assoc :public public))
      (let [[x & xs] args]
        (case x
          "--merge" (recur xs true public paths)
          "--public" (if-let [v (first xs)]
                       (recur (rest xs) merge? v paths)
                       (throw (ex-info "missing value for --public" {:usage true})))
          (if (str/starts-with? x "--")
            (throw (ex-info (str "unknown option " x) {:usage true}))
            (recur xs merge? public (conj paths x))))))))

(defn -main
  "Regenerate the report for bench/results, or combine the given results
  directories into one root. --merge combines even one directory and accepts
  a parent holding per-model results directories; index.html and index.md are
  written at the target root. --public writes the publication-safe tree."
  [& args]
  (let [{:keys [merge? public paths]}
        (try (parse-report-args args)
             (catch Exception e
               (binding [*out* *err*]
                 (println report-usage)
                 (println "bench:report:" (.getMessage e)))
               (System/exit 2)))
        root (u/repo-root)
        given (mapv #(fs/path root %) (remove str/blank? paths))
        dirs (if (seq given) (expand-dirs given) (default-dirs root))]
    (when (empty? dirs)
      (binding [*out* *err*]
        (println "bench:report: no runs under"
                 (if (seq given)
                   (str/join ", " (map str given))
                   (str (u/results-dir root)))
                 "; run mise run bench:run first"))
      (System/exit 1))
    (doseq [d given
            :when (empty? (expand-dirs [d]))]
      (binding [*out* *err*]
        (println "bench:report: no runs under" (str d)))
      (System/exit 1))
    (if public
      (let [p (fs/path public)
            target (if (fs/absolute? p) p (fs/path root public))]
        (println (write-public! root dirs target))
        (System/exit 0))
      (if (and (not merge?) (= 1 (count dirs)))
        (do (println (write! root (first dirs)))
            (System/exit 0))
        (let [target (combined-target root dirs)]
          (when-not target
            (binding [*out* *err*]
              (println "bench:report: the directories have no shared report root;"
                       "name their parent or run them under bench/results"))
            (System/exit 2))
          (println (write-combined! root dirs target))
          (System/exit 0))))))
