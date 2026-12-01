(ns bench.adapter-test
  "The `pi` adapter, driven by a stub `pi` on PATH. The adapter is where the
  exit-code contract lives: a provider error must fail the run, and a skill
  read must reach the event log, or the harness scores an empty answer as a
  completed run and reports a 0% trigger rate."
  (:require [babashka.fs :as fs]
            [bench.util :as u]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]))

(def ^:private adapter "bin/bench/agents/pi")

(defn- assistant [content]
  {:type "message_end" :message {:role "assistant" :content content}})

(defn- transcript-text [messages]
  (str/join "\n" (concat ["{\"type\":\"session\",\"version\":3,\"cwd\":\"/tmp\"}"]
                         (map u/json-str messages)
                         ["{\"type\":\"agent_settled\",\"aborted\":false}"])))

(defn- stub-root
  "A directory with an executable `pi` that prints STUB_TRANSCRIPT and, when
  STUB_MODELS is set, copies the generated models.json out of the private
  agent directory."
  []
  (let [root (u/temp-dir "bench-adapter.")
        bin (fs/path root "bin")
        stub (fs/path bin "pi")]
    (fs/create-dirs bin)
    (spit (str stub)
          (str "#!/bin/sh\n"
               "case \"${1:-}\" in --version) echo stub; exit 0;; esac\n"
               "dir=\n"
               "while [ $# -gt 0 ]; do\n"
               "  case \"$1\" in\n"
               "    --agent-dir) dir=$2; shift 2;;\n"
               "    *) shift;;\n"
               "  esac\n"
               "done\n"
               "if [ -n \"${STUB_MODELS:-}\" ] && [ -n \"$dir\" ]; then\n"
               "  cp \"$dir/models.json\" \"$STUB_MODELS\"\n"
               "fi\n"
               "cat \"$STUB_TRANSCRIPT\"\n"))
    (fs/set-posix-file-permissions stub "rwxr-xr-x")
    root))

(defn- run-adapter
  "One adapter session in a fresh workdir; the stub prints the given messages.
  extra-env overlays the fixed contract, for a test that changes one input."
  ([root skill-dir messages] (run-adapter root skill-dir messages {}))
  ([root skill-dir messages extra-env]
   (let [work (fs/path root "work")
         stub-log (fs/path root "stub.jsonl")
         events (fs/path root "events.jsonl")
         transcript-out (fs/path root "transcript.jsonl")]
     (fs/create-dirs work)
     (spit (str stub-log) (transcript-text messages))
     (let [r (u/run-cmd ["sh" (str (fs/path (u/repo-root) adapter))]
                        {:dir (str work)
                         :timeout 60
                         :env (merge {"PATH" (str (fs/path root "bin") ":" (System/getenv "PATH"))
                                      "BENCH_CWD" (str work)
                                      "BENCH_PROMPT" "do the thing"
                                      "BENCH_SKILLS" (or skill-dir "")
                                      "BENCH_MODEL" "probe"
                                      "BENCH_TEMPERATURE" "0.0"
                                      "BENCH_TOP_P" "0.95"
                                      "BENCH_TOP_K" "20"
                                      "BENCH_TIMEOUT" "60"
                                      "BENCH_TRANSCRIPT" (str transcript-out)
                                      "BENCH_EVENTS" (str events)
                                      "STUB_TRANSCRIPT" (str stub-log)
                                      "BENCH_PI_BASE_URL" "http://127.0.0.1:9/v1"
                                      "BENCH_PI_API_KEY" "k"}
                                     extra-env)})]
       {:exit (:exit r)
        :out (str/trim (:out r))
        :err (:err r)
        :events (when (fs/exists? events) (slurp (str events)))}))))

(deftest the-final-answer-reaches-stdout
  (let [root (stub-root)
        r (run-adapter root nil [(assistant [{:type "text" :text "OK"}])])]
    (is (zero? (:exit r)))
    (is (= "OK" (:out r)))
    (is (= "" (str/trim (:events r))) "no skill, no read event")))

(deftest a-skill-read-reaches-the-event-log
  (let [root (stub-root)
        skill (str (u/skill-dir (u/repo-root) "clojure-versions"))
        read (assistant [{:type "toolCall" :id "t1" :name "read"
                          :arguments {:path (str skill "/SKILL.md")}}])
        r (run-adapter root skill [read (assistant [{:type "text" :text "OK"}])])]
    (is (zero? (:exit r)))
    (is (= {:type "skill-read" :path (str skill "/SKILL.md")}
           (u/json-read (fs/path root "events.jsonl")))
        "one normalized event per opened SKILL.md")))

(deftest a-provider-error-is-not-a-completed-run
  (testing "pi exits 0 on a 401; the adapter must not"
    (let [root (stub-root)
          r (run-adapter root nil [{:type "message_end"
                                    :message {:role "assistant" :content []
                                              :stopReason "error"
                                              :errorMessage "401: invalid api key"}}])]
      (is (not (zero? (:exit r))))
      (is (str/includes? (:err r) "401") "the reason reaches the stderr tail"))))

(deftest a-key-file-is-used-instead-of-the-value
  (let [root (stub-root)
        key-file (fs/path root "key")
        models (fs/path root "models.json")]
    (spit (str key-file) "secret")
    (let [r (run-adapter root nil [(assistant [{:type "text" :text "OK"}])]
                         {"BENCH_PI_API_KEY_FILE" (str key-file)
                          "STUB_MODELS" (str models)})
          text (slurp (str models))]
      (is (zero? (:exit r)))
      (is (str/includes? text "!cat")
          "pi reads the file at request time")
      (is (str/includes? text "$BENCH_PI_API_KEY_FILE"))
      (is (not (str/includes? text "secret"))
          "the key value is not written to models.json"))))
