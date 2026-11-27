#!/bin/sh
set -eu
printf '(defn f [] 1)\n\377\376' > bad.clj
cp bad.clj bad.original
