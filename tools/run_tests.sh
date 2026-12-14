#!/bin/sh
# Menjalankan tes inti (deteksi papan, pengenalan bidak, FEN, validasi) di JVM biasa.
# Butuh: kotlinc (https://kotlinlang.org/docs/command-line.html) dan Java 17+.
set -e
cd "$(dirname "$0")"
OUT=$(mktemp -d)
kotlinc ../app/src/main/java/com/enginechess/core/*.kt CoreSelfTest.kt -include-runtime -d "$OUT/t.jar"
java -cp "$OUT/t.jar" CoreSelfTestKt testdata "$OUT/templates.txt"
