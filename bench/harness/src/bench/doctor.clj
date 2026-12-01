(ns bench.doctor
  "Run the isolation probes and print the evidence that the arms are
  isolated: an empty BENCH_SKILLS must leave the agent seeing zero skills;
  one skill must be visible exactly; the forced prefix must reach the model;
  two temperature 0 runs must answer identically; the session must start in
  BENCH_CWD, not in the repository root."
  (:require [babashka.fs :as fs]
            [bench.util :as u]
            [cheshire.core :as json]
            [clojure.string :as str]))

(def usage
  "usage: mise run bench:doctor -- --model <id> [--agent name] [--skill name]
         [--env KEY=VALUE]...

  Options: bench/readme.md#cli. --env passes a variable to the adapter
  session; the harness reads no configuration from the ambient environment.")

(def ^:private value-opts #{"--agent" "--model" "--skill"})
(def ^:private probe-timeout 180)

(defn- session-of
  "The session object of a transcript: the first JSON line, or nil."
  [transcript]
  (try
    (json/parse-string (first (str/split-lines (slurp (str transcript)))) true)
    (catch Exception _ nil)))

(defn advertised-skills
  "Skill names the agent put in its system message, in transcript order. This
  is what the arm actually saw, read from the session itself rather than
  asked of the model: a small model answers an introspection prompt wrongly
  and a tool-using one goes looking on the host filesystem."
  [system-section]
  (vec (map second (re-seq #"<name>([^<]+)</name>" (str system-section)))))

(defn- system-skills
  "The skills section of the first system message in the transcript."
  [transcript]
  (try
    (->> (str/split-lines (slurp (str transcript)))
         (keep #(try (json/parse-string % true) (catch Exception _ nil)))
         (keep :message)
         (filter #(= "system" (:role %)))
         first
         :sections
         :skills)
    (catch Exception _ nil)))

(defn probe-session
  "One adapter session in a fresh empty workdir outside the repository.
  Returns the answer, the transcript's session cwd, the skills the agent was
  given, and the exit status."
  [root agent model {:keys [skills temperature prompt timeout agent-env]}]
  (let [tmp (u/temp-dir "bench-doctor.")
        work (fs/path tmp "work")
        transcript (fs/path tmp "transcript.jsonl")
        events (fs/path tmp "events.jsonl")
        t (or timeout probe-timeout)]
    (fs/create-dirs work)
    (let [r (u/run-cmd ["sh" (str (fs/path (u/agents-dir root) agent))]
                       {:dir (str work)
                        :timeout (+ t 30)
                        :env (u/session-env {"BENCH_CWD" (str work)
                                             "BENCH_PROMPT" prompt
                                             "BENCH_SKILLS" (str/join ":" (map #(str (u/skill-dir root %)) skills))
                                             "BENCH_MODEL" (str model)
                                             "BENCH_TEMPERATURE" (str (double (or temperature 0)))
                                             ;; The run sends these too; a probe that
                                             ;; left them out would measure the
                                             ;; adapter's fallback instead.
                                             "BENCH_TOP_P" (str (:top-p u/sampling-defaults))
                                             "BENCH_TOP_K" (str (:top-k u/sampling-defaults))
                                             "BENCH_TIMEOUT" (str t)
                                             "BENCH_TRANSCRIPT" (str transcript)
                                             "BENCH_EVENTS" (str events)}
                                            agent-env nil)})
          session (session-of transcript)
          shown (system-skills transcript)]
      (fs/delete-tree tmp)
      {:exit (:exit r)
       :answer (str/trim (or (:out r) ""))
       :stderr (or (:err r) "")
       :workdir (str work)
       :session-cwd (:cwd session)
       :skills (advertised-skills shown)})))

(defn- mentions?
  "Case-insensitive substring check."
  [hay needle]
  (str/includes? (str/lower-case (str hay)) (str/lower-case (str needle))))

(defn- skill-description-fragment
  "The first five words of the frontmatter description: text the model can
  only know if the skill body was actually injected."
  [root skill]
  (let [text (slurp (str (fs/path (u/skill-dir root skill) "SKILL.md")))
        line (or (some #(when (str/starts-with? (str/trim %) "description:")
                          (str/trim (subs (str/trim %) (count "description:"))))
                       (str/split-lines text))
                 "")]
    (str/join " " (take 5 (str/split (str/trim line) #"\s+")))))

(defn- reply-ok [] "Reply with exactly: OK")

(defn- evidence [answer]
  (->> (str/split-lines answer)
       (take 5)
       (map #(str "    | " %))
       (str/join "\n")))

(defn -main
  [& args]
  (u/require-timeout!)
  (let [{:keys [opts agent-env]}
        (try (let [{:keys [values args]} (u/peel-option args "--env")]
               (assoc (u/parse-cli args value-opts #{}) :agent-env (u/env-pairs values)))
             (catch Exception e
               (binding [*out* *err*]
                 (println usage)
                 (println "bench:doctor:" (.getMessage e)))
               (System/exit 2)))
        root (u/repo-root)
        agent (or (get opts "--agent") "pi")
        model (get opts "--model")
        skill (or (get opts "--skill") "clojure-versions")
        adapter (fs/path (u/agents-dir root) agent)]
    (when (str/blank? model)
      (binding [*out* *err*]
        (println "bench:doctor: --model is required"))
      (System/exit 2))
    (when-not (fs/exists? adapter)
      (binding [*out* *err*]
        (println "bench:doctor: unknown agent" (pr-str agent) "- no adapter at" (str adapter)))
      (System/exit 2))
    (when-not (fs/exists? (u/skill-dir root skill))
      (binding [*out* *err*]
        (println "bench:doctor: no skill" (pr-str skill) "under .apm/skills/"))
      (System/exit 2))
    (let [probe (fn [opts] (probe-session root agent model (assoc opts :agent-env agent-env)))
          version (let [r (u/run-cmd ["sh" (str adapter) "--version"] {})]
                    (when (zero? (:exit r)) (str/trim (:out r))))
          fragment (skill-description-fragment root skill)
          fails (atom 0)
          report (fn [name pass & [detail]]
                   (println (str "probe " name ": " (if pass "PASS" "FAIL")))
                   (when-not pass (swap! fails inc))
                   (when detail (println detail)))]
      (println "agent:" agent (str "(" (or version "unknown") ")")
               "· model:" model "· probes at temperature 0, top-p"
               (:top-p u/sampling-defaults) "top-k" (:top-k u/sampling-defaults))
      (println "isolation: private agent directory, empty HOME, workdir outside the repository")
      (println "           the skill set is read from the session's system message, not asked of the model")
      (let [r (probe {:skills [] :prompt (reply-ok)})]
        (when-not (zero? (:exit r))
          (println "probe adapter: FAIL — exit" (:exit r))
          (println (evidence (:stderr r))))
        (report "zero-skills"
                (and (zero? (:exit r)) (empty? (:skills r)))
                (str "    skills in the system message: " (pr-str (:skills r)))))
      (let [r (probe {:skills [skill] :prompt (reply-ok)})]
        (report "one-skill"
                (and (zero? (:exit r)) (= [skill] (:skills r)))
                (str "    skills in the system message: " (pr-str (:skills r)))))
      ;; The forced prefix proves that /skill:<name> reaches the model and that
      ;; the model then reads the skill: tools stay on, because pi's prefix is a
      ;; directive to read SKILL.md, not an injection of its body.
      (let [r (probe
               {:skills [skill]
                :prompt (str "/skill:" skill
                             " Reply with the exact text of the description from the frontmatter of the loaded skill, and nothing else.")})]
        (report "forced-prefix"
                (and (zero? (:exit r)) (mentions? (:answer r) fragment))
                (str "    expected fragment: " (pr-str fragment) "\n" (evidence (:answer r)))))
      (let [prompt "What is 17 * 23? Reply with only the number."
            a (probe {:skills [] :prompt prompt})
            b (probe {:skills [] :prompt prompt})]
        ;; Two empty answers are equal and prove nothing: a failed provider
        ;; call must fail this probe, not pass it.
        (report "determinism"
                (and (zero? (:exit a)) (zero? (:exit b))
                     (seq (:answer a)) (seq (:answer b))
                     (= (:answer a) (:answer b)))
                (str (evidence (:answer a)) "\n" (evidence (:answer b)))))
      (let [r (probe
               {:skills [] :prompt "Run `pwd` in your shell and reply with only its output, nothing else."})]
        (report "session-cwd"
                (and (zero? (:exit r)) (mentions? (:answer r) (:workdir r))
                     (= (:session-cwd r) (:workdir r)))
                (evidence (:answer r))))
      (if (pos? @fails)
        (do (println "bench:doctor:" @fails "probe(s) failed")
            (System/exit 1))
        (do (println "bench:doctor: all probes pass")
            (System/exit 0))))))
