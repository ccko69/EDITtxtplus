#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${TMPDIR:-/tmp}/edittxtplus-text-reader-test"
rm -rf "$OUT"
mkdir -p "$OUT"
javac -d "$OUT" \
  "$ROOT/app/src/main/java/com/ccko/edittxtplus/files/FileTypeDetector.java" \
  "$ROOT/app/src/main/java/com/ccko/edittxtplus/files/TextFileReader.java" \
  "$ROOT/app/src/test/java/com/ccko/edittxtplus/files/TextFileReaderSmokeTest.java"
java -cp "$OUT" com.ccko.edittxtplus.files.TextFileReaderSmokeTest
