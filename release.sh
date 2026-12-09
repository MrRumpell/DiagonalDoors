#!/usr/bin/env bash
# Builds the mod and leaves the uploadable jar in release/, named for the mod page.
set -euo pipefail
cd "$(dirname "$0")"

./build.sh
VERSION=$(grep -E '^version = ' src/META-INF/neoforge.mods.toml | head -1 | cut -d'"' -f2)

# the same mod version ships for more than one game version, so the file name
# carries the game version too and the 1.21.1 file is never overwritten
MC_VERSION="1.21.4"

mkdir -p release
NAME="DiagonalDoors-${VERSION}+${MC_VERSION}.jar"
cp -f DiagonalDoorsJava.jar "release/$NAME"
( cd release && sha256sum "$NAME" > "$NAME.sha256" )

echo "release/$NAME"
