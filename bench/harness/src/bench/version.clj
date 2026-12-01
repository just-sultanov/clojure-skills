(ns bench.version
  "The fixed ordering :min-version compares with: numeric per component
  (1.9 sorts below 1.10), a pre-release sorts below its final
  (1.13.0-alpha11 below 1.13.0), and a two-part minimum such as 1.13
  admits the pre-releases of that minor, because the version matrix dates
  a form by the alpha that introduced it."
  (:require [clojure.string :as str]))

(defn- pre-identifiers
  "\"alpha11\" → (\"alpha\" 11); identifiers compare pairwise, numbers
  numerically and lexicals lexically, numbers first."
  [pre]
  (mapcat (fn [id]
            (->> (re-seq #"\d+|\D+" id)
                 (map #(or (parse-long %) %))))
          (str/split pre #"\.")))

(defn parse
  "\"1.13.0-alpha11\" → {:major 1 :minor 13 :patch 0 :pre (\"alpha\" 11)}.
   A two-component version keeps :short true: 1.13 names the 1.13 line,
  pre-releases included. nil when the string is not a version."
  [s]
  (when (string? s)
    (let [[core pre] (str/split s #"-" 2)
          parts (str/split core #"\.")
          [major minor patch] (mapv parse-long parts)]
      (when (and (number? major) (number? minor))
        {:major major
         :minor minor
         :patch (if (number? patch) patch 0)
         :pre (when pre (pre-identifiers pre))
         :short (= 2 (count parts))}))))

(defn- cmp-identifiers [a b]
  (loop [a a b b]
    (cond
      (and (empty? a) (empty? b)) 0
      (empty? a) -1
      (empty? b) 1
      :else (let [x (first a)
                  y (first b)
                  r (cond (and (number? x) (number? y)) (compare x y)
                          (number? x) -1
                          (number? y) 1
                          :else (compare x y))]
              (if (zero? r) (recur (rest a) (rest b)) r)))))

(defn- cmp-full [v m]
  (let [c (compare [(:major v) (:minor v) (:patch v)]
                   [(:major m) (:minor m) (:patch m)])]
    (if (not= 0 c)
      c
      (let [a (:pre v) b (:pre m)]
        (cond
          (and (nil? a) (nil? b)) 0
          (nil? a) 1
          (nil? b) -1
          :else (cmp-identifiers a b))))))

(defn at-least?
  "Is version at or above min under the fixed ordering? nil when either
  side does not parse."
  [version min]
  (let [v (parse version) m (parse min)]
    (when (and v m)
      (if (:short m)
        (or (> (:major v) (:major m))
            (and (= (:major v) (:major m)) (>= (:minor v) (:minor m))))
        (>= (cmp-full v m) 0)))))
