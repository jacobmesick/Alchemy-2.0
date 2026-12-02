#!/bin/bash
# Builds "Alchemy Plus" (core only) into dist-plus/AlchemyPlus.jar - a single runnable jar
# that bundles the libraries Alchemy needs on Windows. Modules are built separately.
set -e
cd "$(dirname "$0")"
OUT=build-plus
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/fat" dist-plus

LIBS="lib/foxtrot.jar lib/jpf/jpf.jar lib/jpf/commons-logging.jar lib/PDFRenderer.jar lib/itext.jar
      lib/mime-util.jar lib/jpen/jpen-2.jar lib/miglayout.jar lib/beads.jar
      lib/batik/batik-awt-util.jar lib/batik/batik-dom.jar lib/batik/batik-ext.jar
      lib/batik/batik-svggen.jar lib/batik/batik-util.jar lib/batik/batik-xml.jar lib/batik/xml-apis.jar"
CP=$(for j in $LIBS lib/quaqua/quaqua.jar; do [ -f "$j" ] && printf '%s:' "$j"; done)

# 1. Compile the core (modules live in their own zips)
if ! javac --release 8 -nowarn -encoding ISO-8859-1 -cp "$CP" -d "$OUT/classes" \
    $(find src/org/alchemy/core src/org/alchemy/spout -name '*.java') > "$OUT/javac.log" 2>&1; then
    grep -v 'Picked up' "$OUT/javac.log"; echo "BUILD FAILED"; exit 1
fi

# 2. Resources: translations and images
cp src/org/alchemy/core/*.properties "$OUT/classes/org/alchemy/core/"
mkdir -p "$OUT/classes/org/alchemy/data" && cp -r src/org/alchemy/data/. "$OUT/classes/org/alchemy/data/"

# 3. Fat jar: libraries first, then our classes on top
for j in $LIBS; do [ -f "$j" ] && (cd "$OUT/fat" && unzip -qo "../../$j" -x 'META-INF/*'); done
cp -r "$OUT/classes/." "$OUT/fat/"
printf 'Main-Class: org.alchemy.core.Alchemy\n' > "$OUT/manifest.mf"
(cd "$OUT/fat" && jar cfm ../../dist-plus/AlchemyPlus.jar ../manifest.mf .)
ls -la dist-plus/AlchemyPlus.jar
