#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
output=$(mktemp -d)
trap 'rm -rf "$output"' EXIT
# The full gameplay fixtures exceed the Kotlin CLI default 256 MiB heap.
export JAVA_OPTS="${JAVA_OPTS:--Xmx1400m -Xms64m}"
kotlinc tests/logic/*.kt app/src/main/java/it/pryder/explodearena/ArenaLightField.kt app/src/main/java/it/pryder/explodearena/ArenaRasterSpec.kt app/src/main/java/it/pryder/explodearena/SpriteStrip.kt app/src/main/java/it/pryder/explodearena/SpriteFootprint.kt app/src/main/java/it/pryder/explodearena/PaintedCostume.kt app/src/main/java/it/pryder/explodearena/FootstepDust.kt app/src/main/java/it/pryder/explodearena/Game.kt app/src/main/java/it/pryder/explodearena/FixedArenaClock.kt app/src/main/java/it/pryder/explodearena/ArenaCatalog.kt app/src/main/java/it/pryder/explodearena/ArcadeStageLayout.kt app/src/main/java/it/pryder/explodearena/ArcadeProgress.kt app/src/main/java/it/pryder/explodearena/ForegroundSoundEffects.kt app/src/main/java/it/pryder/explodearena/SoundCuePriority.kt app/src/main/java/it/pryder/explodearena/MusicFocus.kt app/src/main/java/it/pryder/explodearena/ShockwaveVisual.kt app/src/main/java/it/pryder/explodearena/OriginalAi.kt app/src/main/java/it/pryder/explodearena/BlastForecast.kt app/src/main/java/it/pryder/explodearena/OriginalCharacterMotion.kt -include-runtime -d "$output/test.jar"
python3 tests/logic/export_maps.py > "$output/maps.txt"
java -jar "$output/test.jar" "$output/maps.txt"
