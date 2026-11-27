#!/bin/sh
set -eu
printf '(defn f [] 1)\n' > target.clj
printf '(defn f [] 2)\n' > expected.clj
ln -s target.clj link.clj
