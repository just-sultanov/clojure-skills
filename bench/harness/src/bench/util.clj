(ns bench.util
  "Shared harness helpers: repository paths, subprocesses, JSON, tree hashing."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [cheshire.core :as json]
            [clojure.string :as str]))

(defn repo-root
  "Repository root: BENCH_ROOT when a wrapper set it, git otherwise."
  []
  (or (System/getenv "BENCH_ROOT")
      (str/trim (or (:out (p/sh "git rev-parse --show-toplevel")) ""))))

(defn skills-dir [root] (fs/path root ".apm" "skills"))
(defn skill-dir [root skill] (fs/path root ".apm" "skills" skill))
(defn scenarios-dir [root] (fs/path root "bench" "scenarios"))
(defn canned-dir [root] (fs/path root "bench" "canned"))
(defn results-dir [root] (fs/path root "bench" "results"))
(defn agents-dir [root] (fs/path root "bin" "bench" "agents"))

(def sampling-defaults
  "What the harness sends when the caller does not override it; the pi adapter
  applies the same fallbacks."
  {:top-p 0.95 :top-k 20})

(def ^:private child-env-keys
  "What a child process inherits from the parent: enough to start a command
  and reach a provider over the network. Everything a run needs beyond this
  arrives through :env, which the harness passes explicitly."
  ["PATH" "TMPDIR" "LANG" "LC_ALL"
   "HTTP_PROXY" "HTTPS_PROXY" "NO_PROXY"
   "http_proxy" "https_proxy" "no_proxy"
   "SSL_CERT_FILE" "SSL_CERT_DIR"])

(defn child-env
  "The environment a child process gets when the caller passes :env:
  child-env-keys and nothing else. Values the harness needs are passed down
  explicitly, so no host variable changes what a run measures and a run cannot
  read the host's credentials. A command without :env inherits the whole
  environment, which git and clojure need."
  ([] (child-env (System/getenv)))
  ([parent] (select-keys parent child-env-keys)))

(defn peel-option
  "Split a repeatable `name value` option out of args, leaving the rest for
  parse-cli, which keeps one value per option. Returns {:values [...] :args
  [...]}; a missing value aborts with a usage hint."
  [args name]
  (loop [in args picked [] kept []]
    (cond
      (empty? in) {:values picked :args kept}
      (= name (first in)) (if-let [v (second in)]
                            (recur (drop 2 in) (conj picked v) kept)
                            (throw (ex-info (str "missing value for " name) {:usage true})))
      :else (recur (rest in) picked (conj kept (first in))))))

(defn env-pairs
  "KEY=VALUE strings to a map; the value may contain `=`. Aborts on a pair
  without `=` or on a name that is not a variable name, so a typo fails here
  instead of in a paid run."
  [pairs]
  (into {}
        (for [p pairs
              :let [[k v] (str/split p #"=" 2)]]
          (cond
            (nil? v) (throw (ex-info (str "expected KEY=VALUE, got " (pr-str p)) {:usage true}))
            (not (re-matches #"[A-Za-z_][A-Za-z0-9_]*" k))
            (throw (ex-info (str (pr-str k) " is not a variable name") {:usage true}))
            :else [k v]))))

(defn session-env
  "Environment for an adapter session: the harness's own values win over the
  caller's --env pairs, so a stray BENCH_SKILLS or BENCH_CWD cannot change the
  arm. extra-env is test injection and wins last."
  [env agent-env extra-env]
  (merge agent-env env extra-env))

(defn clear-dir!
  "Remove a directory if it exists, so a fresh fixture copy starts empty."
  [p]
  (when (fs/exists? p) (fs/delete-tree p)))

(def ^:private no-stdin
  "An empty stdin for every child. The harness never feeds a command input,
  and pi reads stdin to EOF for piped context, so an inherited pipe would
  block the run until the timeout."
  (fn [] (java.io.ByteArrayInputStream. (byte-array 0))))

(def ^:private timeout-command
  "timeout(1) is GNU coreutils; macOS ships the same tool as gtimeout(1)
  once coreutils is installed. Resolve it once, not per run."
  (delay (letfn [(which [name]
                   (let [r (p/sh ["sh" "-c" (str "command -v " name)]
                                 {:out :string :err :string})
                         out (str/trim (or (:out r) ""))]
                     (when (seq out) out)))]
           (or (which "timeout") (which "gtimeout")))))

(defn timeout-cmd
  "The timeout binary this machine has, or nil."
  []
  @timeout-command)

(defn require-timeout!
  "Fail with a clear message when neither timeout(1) nor gtimeout(1) exists,
  instead of letting the scorer throw 'Cannot run program \"timeout\"'."
  []
  (when-not (timeout-cmd)
    (binding [*out* *err*]
      (println "bench: timeout(1) or gtimeout(1) is required;"
               "install GNU coreutils (macOS: brew install coreutils)"))
    (System/exit 2)))

(defn run-cmd
  "Run cmd (vector) in dir. timeout-sec wraps the command with timeout(1) (or
  gtimeout(1) on macOS): exit 124 means the timeout expired. env replaces the
  environment with (child-env) overlaid by env. A missing executable is a
  failed command, not an exception."
  [cmd {:keys [dir timeout env]}]
  (let [cmd (mapv str (if timeout
                        (into [(or (timeout-cmd) "timeout") (str timeout)] cmd)
                        cmd))
        r (try
            (p/sh cmd (cond-> {:dir (some-> dir str) :out :string :err :string
                               :in (no-stdin)}
                        env (assoc :env (merge (child-env) env))))
            (catch Exception e
              {:exit 127 :out "" :err (str "bench: " (.getMessage e))}))]
    {:exit (or (:exit r) -1) :out (or (:out r) "") :err (or (:err r) "")}))

(defn json-write [path value]
  (spit (str path) (json/generate-string value {:pretty true})))

(defn json-read [path]
  (json/parse-string (slurp (str path)) true))

(defn json-str [value]
  (json/generate-string value))

(defn temp-dir [prefix]
  (str (fs/create-temp-dir {:prefix prefix})))

(defn csv-set
  "Comma-separated values to a set; nil when the string is empty."
  [s]
  (when (seq s)
    (->> (str/split s #",") (map str/trim) (remove str/blank?) set)))

(defn parse-cli
  "Split args into {:opts {--k v} :flags #{--f}}. value-opts and flag-opts are
  sets of literal option names; an unknown option, or a value option without a
  value, aborts with a usage hint."
  [args value-opts flag-opts]
  (loop [args args opts {} flags #{}]
    (if (empty? args)
      {:opts opts :flags flags}
      (let [[x & xs] args]
        (cond
          (contains? value-opts x)
          (if (seq xs)
            (recur (rest xs) (assoc opts x (first xs)) flags)
            (throw (ex-info (str "missing value for " x) {:usage true})))
          (contains? flag-opts x)
          (recur xs opts (conj flags x))
          :else (throw (ex-info (str "unknown option " x) {:usage true})))))))

(defn opt-long
  "A parsed value option: nil when absent, an exception when unparsable."
  [opts k]
  (when-some [s (get opts k)]
    (or (parse-long s)
        (throw (ex-info (str k " must be an integer, got " (pr-str s)) {:usage true})))))

(defn opt-double
  "A parsed double option: nil when absent, an exception when unparsable."
  [opts k]
  (when-some [s (get opts k)]
    (or (parse-double s)
        (throw (ex-info (str k " must be a number, got " (pr-str s)) {:usage true})))))

(defn tree-hash
  "Stable SHA-256 over a directory: sorted relative paths, bytes, NUL."
  [dir]
  (let [d (str dir)
        rels (->> (fs/glob d "**")
                  (filter fs/regular-file?)
                  (map #(str (fs/relativize d %)))
                  (sort))
        md (java.security.MessageDigest/getInstance "SHA-256")]
    (doseq [rel rels]
      (.update md (.getBytes rel "UTF-8"))
      (.update md (.getBytes "\000" "UTF-8"))
      (.update md (fs/read-all-bytes (fs/path d rel))))
    (apply str (map #(format "%02x" %) (.digest md)))))
