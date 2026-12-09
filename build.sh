#!/usr/bin/env bash
# Compiles the mod against the jars the game already ships with (no Gradle needed)
# and drops it into the instance's mods folder.
set -euo pipefail
cd "$(dirname "$0")"

# 1.21.4 / NeoForge 21.4.x branch
L="/home/devinb/.local/share/multimc/libraries"
MC="$L/net/minecraft/client/1.21.4-20241203.161809/client-1.21.4-20241203.161809-srg.jar"
NF="$L/net/neoforged/neoforge/21.4.161/neoforge-21.4.161-universal.jar"
BUS="$L/net/neoforged/bus/8.0.5/bus-8.0.5.jar"
LOADER="$L/net/neoforged/fancymodloader/loader/4.0.45/loader-4.0.45.jar"
JOML=$(find "$L/org/joml" -name "joml-*.jar" | grep -v sources | head -1)
DIST="$L/net/neoforged/mergetool/2.0.0/mergetool-2.0.0-api.jar"   # net.neoforged.api.distmarker.Dist
MODS="/home/devinb/.local/share/multimc/instances/DEV NeoForge 1.21.4/.minecraft/mods"

# libraries MC itself needs to typecheck against (datafixerupper, brigadier, ...)
EXTRA=$(find "$L/com/mojang" -name "*.jar" | grep -viE "sources|javadoc|1.7.9|1.5.13" | tr "\n" ":")

rm -rf build
mkdir -p build/classes/META-INF

javac -nowarn -classpath "$MC:$NF:$BUS:$LOADER:$JOML:$DIST:$EXTRA" -d build/classes src/diagonaldoors/*.java

cp -r assets data build/classes/
cp src/META-INF/neoforge.mods.toml build/classes/META-INF/
cp src/pack.mcmeta build/classes/

rm -f DiagonalDoorsJava.jar
( cd build/classes && zip -r -X ../../DiagonalDoorsJava.jar . > /dev/null )

cp -f DiagonalDoorsJava.jar "$MODS/DiagonalDoorsJava.jar"
echo "built and installed: $MODS/DiagonalDoorsJava.jar"
