#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build
stage=$(mktemp -d build/jar.XXXXXX)
trap 'rm -rf "$stage"' EXIT
javac --release 17 -encoding UTF-8 -d "$stage/classes" -sourcepath src src/jforge/Main.java
jar --create --file "$stage/JForge.jar" --main-class jforge.Main -C "$stage/classes" .
mv "$stage/JForge.jar" JForge.jar
echo "Built JForge.jar"
