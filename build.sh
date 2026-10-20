#!/bin/sh
# Compiles the Java code into godot/engine/leduc-holdem.jar. Run the game: java -jar godot/engine/leduc-holdem.jar
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac --release 17 -encoding UTF-8 -d out $(find src/main/java -name '*.java')
jar --create --file godot/engine/leduc-holdem.jar --main-class leduc.Launcher -C out .
echo "Built godot/engine/leduc-holdem.jar"
