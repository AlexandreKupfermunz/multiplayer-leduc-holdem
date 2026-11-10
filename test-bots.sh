#!/bin/sh
# Builds the project, then runs the bot tester. Every option is passed on, e.g.:
#   ./test-bots.sh --bots mybot --suite        (see README_BOTS.md, or ./test-bots.sh --help)
set -e
cd "$(dirname "$0")"
./build.sh > /dev/null
java -cp godot/engine/leduc-holdem.jar testing.BotTester "$@"
