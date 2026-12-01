(ns bench.util-test
  (:require [bench.util :as u]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]))

(deftest child-env-carries-the-process-basics-only
  (let [env (u/child-env {"PATH" "/bin" "HOME" "/root" "GITLAB_TOKEN" "secret"
                          "BENCH_PI_BASE_URL" "http://x/v1"})]
    (is (= "/bin" (get env "PATH")))
    (testing "nothing else from the host reaches the child"
      (is (not (contains? env "HOME")))
      (is (not (contains? env "GITLAB_TOKEN")))
      (is (not (contains? env "BENCH_PI_BASE_URL"))))))

(deftest env-pairs-parse-key-value-and-reject-typos
  (is (= {"A" "1" "URL" "http://x/v1?k=v"}
         (u/env-pairs ["A=1" "URL=http://x/v1?k=v"])))
  (is (= {"EMPTY" ""} (u/env-pairs ["EMPTY="])))
  (is (thrown? Exception (u/env-pairs ["NOEQUALS"])))
  (is (thrown? Exception (u/env-pairs ["1BAD=x"])))
  (is (thrown? Exception (u/env-pairs ["BAD-NAME=x"]))))

(deftest the-harness-contract-beats-the-caller-env
  (let [env (u/session-env {"BENCH_SKILLS" "" "BENCH_PROMPT" "p"}
                           {"BENCH_SKILLS" "/repo/.apm/skills/clojure-style"
                            "BENCH_PI_BASE_URL" "http://x/v1"}
                           {"BENCH_REPLAY_ENTRY" "/canned"})]
    (is (= "" (get env "BENCH_SKILLS")))
    (is (= "p" (get env "BENCH_PROMPT")))
    (is (= "http://x/v1" (get env "BENCH_PI_BASE_URL"))
        "adapter configuration still reaches the session")
    (is (= "/canned" (get env "BENCH_REPLAY_ENTRY")))))

(deftest peel-option-collects-every-occurrence-and-keeps-the-rest
  (let [{:keys [values args]} (u/peel-option ["--model" "m" "--env" "A=1" "--dry-run"
                                              "--env" "B=2"] "--env")]
    (is (= ["A=1" "B=2"] values))
    (is (= ["--model" "m" "--dry-run"] args)))
  (is (thrown? Exception (u/peel-option ["--env"] "--env"))))

(deftest a-command-with-env-loses-the-host-and-keeps-its-own
  (is (= "x" (str/trim (:out (u/run-cmd ["sh" "-c" "echo ${FOO:-none}"] {:env {"FOO" "x"}})))))
  (is (= "dropped" (str/trim (:out (u/run-cmd ["sh" "-c" "echo ${HOME:-dropped}"]
                                              {:env {"FOO" "x"}}))))
      "the agent must not read the host's home directory through the adapter")
  (is (= "path" (str/trim (:out (u/run-cmd ["sh" "-c" "echo ${PATH:+path}"]
                                           {:env {"FOO" "x"}}))))))

(deftest a-command-without-env-inherits
  (is (= "inherited" (str/trim (:out (u/run-cmd ["sh" "-c" "echo ${HOME:+inherited}"] {}))))))

(deftest a-command-never-blocks-on-stdin
  ;; pi reads stdin to EOF for piped context; an inherited pipe hangs a run.
  (let [r (u/run-cmd ["sh" "-c" "cat >/dev/null; echo done"] {:timeout 10})]
    (is (= 0 (:exit r)))
    (is (= "done" (str/trim (:out r))))))

(deftest a-missing-command-is-a-failed-run
  (let [r (u/run-cmd ["definitely-not-a-command-xyz"] {})]
    (is (= 127 (:exit r)))
    (is (str/includes? (:err r) "definitely-not-a-command-xyz"))))
