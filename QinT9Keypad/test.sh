#!/usr/bin/env bash
# Runs the multi-tap, dictionary and prediction checks on a plain JVM.
set -euo pipefail
cd "$(dirname "$0")"
rm -rf build/test && mkdir -p build/test
javac -nowarn -encoding UTF-8 -d build/test \
    src/com/qint9/keyboard/TapEngine.java \
    src/com/qint9/keyboard/WordIndex.java \
    src/com/qint9/keyboard/PredictEngine.java \
    test/TapEngineTest.java \
    test/PredictEngineTest.java
java -cp build/test TapEngineTest
java -cp build/test PredictEngineTest
