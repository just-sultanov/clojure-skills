#!/bin/sh
set -eu
printf '(defn f [] 1)\n' > target.clj
ln -s target.clj link.clj
