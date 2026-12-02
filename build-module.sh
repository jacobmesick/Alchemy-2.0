#!/bin/bash
# build-module.sh <module-dir> <out-dir> : compiles a module (src/, plugin.xml, data/) against Alchemy Plus into a zip
set -e
M="$1"; OUT="$2"; ROOT="$(cd "$(dirname "$0")" && pwd)"
TMP=$(mktemp -d)
CP="$ROOT/build-plus/classes:$ROOT/lib/beads.jar:$ROOT/lib/jpen/jpen-2.jar"
if ! javac --release 8 -nowarn -encoding ISO-8859-1 -cp "$CP" -d "$TMP" $(find "$M/src" -name '*.java') > "$TMP.log" 2>&1; then grep -v "Picked up" "$TMP.log"; echo "FAILED: $M"; exit 1; fi
cp "$M/plugin.xml" "$TMP/"; [ -d "$M/data" ] && cp -r "$M/data" "$TMP/"
ID=$(grep -o 'plugin id="[^"]*" version="[^"]*"' "$M/plugin.xml" | sed 's/plugin id="\([^"]*\)" version="\([^"]*\)"/\1-\2/')
mkdir -p "$OUT"; (cd "$TMP" && zip -qr "$OUT/$ID.zip" .); rm -rf "$TMP"; echo "$OUT/$ID.zip"
