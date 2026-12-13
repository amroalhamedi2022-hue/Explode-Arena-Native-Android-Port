#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
target=app/src/main/assets/levels/battle
mkdir -p "$target"
javac -d "$out" tools/BattleTerrain.java tools/BattleProps.java
for id in {18..40}; do
    python3 tools/export_static_arena_reference.py "$id" "$out/$id"
    sha256sum "app/src/main/assets/levels/lvl0$id.json" | cut -d' ' -f1 > "$target/lvl0$id.sha256"
done
java -cp "$out" BattleTerrain "$out" "$target"
java -cp "$out" BattleProps "$target"
