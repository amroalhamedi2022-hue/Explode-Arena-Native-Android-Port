#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
output=$(mktemp -d)
trap 'rm -rf "$output"' EXIT
kotlinc app/src/main/java/it/pryder/explodearena/HeroMenuPalette.kt app/src/main/java/it/pryder/explodearena/OriginalMenuPaths.kt app/src/main/java/it/pryder/explodearena/MenuMotion.kt app/src/main/java/it/pryder/explodearena/JoystickInput.kt app/src/main/java/it/pryder/explodearena/ArcadeHudLayout.kt app/src/main/java/it/pryder/explodearena/FaithfulStageHudLayout.kt tests/menu/FaithfulStageHudLayoutTest.kt tests/menu/ArcadeHudLayoutTest.kt tests/menu/MenuMotionTest.kt tests/menu/JoystickInputTest.kt -include-runtime -d "$output/test.jar"
java -jar "$output/test.jar"
