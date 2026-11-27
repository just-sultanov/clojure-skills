#!/bin/sh
set -eu
printf '(defn f [] 1)\r\n' > crlf.clj
printf '(defn f [] 2)\r\n' > crlf.expected
