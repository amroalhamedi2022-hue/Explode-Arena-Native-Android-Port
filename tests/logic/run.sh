#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
output=$(mktemp -d)
trap 'rm -rf "$output"' EXIT
kotlinc tests/logic/*.kt app/src/main/java/it/pryder/explodearena/Game.kt app/src/main/java/it/pryder/explodearena/ForegroundSoundEffects.kt app/src/main/java/it/pryder/explodearena/ShockwaveVisual.kt app/src/main/java/it/pryder/explodearena/OriginalAi.kt app/src/main/java/it/pryder/explodearena/OriginalCharacterMotion.kt -include-runtime -d "$output/test.jar"
java -jar "$output/test.jar"
