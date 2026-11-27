#!/bin/sh
set -eu
printf '\357\273\277(defn f [] 1)\n' > bom.clj
printf '\357\273\277(defn f [] 2)\n' > bom.expected
