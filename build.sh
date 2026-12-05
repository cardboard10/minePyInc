#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
./gradlew build "$@"

echo ""
echo "Build complete:"
echo "  Plugin JAR:   build/libs/"
echo "  Resourcepack: build/resourcepack/"
