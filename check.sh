#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build
stage=$(mktemp -d build/check.XXXXXX)
trap 'rm -rf "$stage"' EXIT
javac --release 17 -encoding UTF-8 -d "$stage" -sourcepath "src:tests" tests/jforge/ui/ProjectChecks.java
java -Djava.awt.headless=true -cp "$stage" jforge.ui.ProjectChecks "$@"
