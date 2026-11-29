#!/bin/sh
set -eu
printf '(defn f [] 1)\n(defn g [] 2)\r\n' > mixed.clj
