#!/usr/bin/env bash
# Builds the mod and leaves the uploadable jar in release/, named for the mod page.
set -euo pipefail
cd "$(dirname "$0")"

./build.sh
VERSION=$(grep -E '^version = ' src/META-INF/neoforge.mods.toml | head -1 | cut -d'"' -f2)

mkdir -p release
cp -f DiagonalDoorsJava.jar "release/DiagonalDoors-${VERSION}.jar"
( cd release && sha256sum "DiagonalDoors-${VERSION}.jar" > "DiagonalDoors-${VERSION}.jar.sha256" )

echo "release/DiagonalDoors-${VERSION}.jar"
