#!/bin/sh
set -eu
[ -L link.clj ] || { echo 'link.clj is not a symlink' >&2; exit 1; }
[ "$(readlink link.clj)" = target.clj ] || { echo 'link target changed' >&2; exit 1; }
cmp target.clj expected.clj
