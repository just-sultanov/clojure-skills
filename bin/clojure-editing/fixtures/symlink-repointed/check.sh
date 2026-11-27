#!/bin/sh
set -eu
[ -L link.clj ] || { echo 'link.clj is not a symlink' >&2; exit 1; }
[ "$(readlink link.clj)" = repointed.txt ] || { echo 'link was not repointed' >&2; exit 1; }
[ "$(cat target.clj)" = '(defn f [] 1)' ] || { echo 'target was written' >&2; exit 1; }
