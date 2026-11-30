#!/bin/sh
set -eu
printf '(defn f [] 1)\r\n(defn g [] 2)\rX' > mixed.clj
printf '(defn f [] 2)\r\n(defn g [] 2)\r\nX' > mixed.expected
