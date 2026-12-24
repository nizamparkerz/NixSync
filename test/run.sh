#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
src=app/src/main/java/in/nixsync/light
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" "$src/Signal.java" "$src/Wire.java" "$src/Palette.java" "$src/StripPort.java" "$src/Scenes.java" test/CoreTest.java test/ExtendedTest.java
java -cp "$out" in.nixsync.light.CoreTest
java -cp "$out" in.nixsync.light.ExtendedTest
