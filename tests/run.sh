#!/usr/bin/env bash
# Runs on a plain JDK and Python 3. No Android SDK, phone or tag needed.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT

# Replay 191 recorded advertisements through the tag filter, then test the transfer codes.
javac -encoding UTF-8 -d "$tmp" src/Identity.java tests/IdentityTest.java
python3 tests/replay.py | java -cp "$tmp" app.tagfinder.ap864097.IdentityTest trace

# Connection state machine, saved location and map projection.
javac -encoding UTF-8 -d "$tmp" src/Place.java src/Slippy.java src/WatchState.java tests/WatchTest.java
java -cp "$tmp" app.tagfinder.ap864097.WatchTest
