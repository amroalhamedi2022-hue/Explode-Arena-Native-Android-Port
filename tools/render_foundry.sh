#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" tools/Foundry.java
for n in 14 15 16 17; do
    level=app/src/main/assets/levels/lvl0$n.json
    base=app/src/main/assets/levels/hd/lvl0$n
    python3 - "$level" <<'PY' | java -Djava.awt.headless=true -cp "$out" Foundry "$n" "$base.png"
import json, sys
with open(sys.argv[1]) as source:
    m = json.load(source)
wall = m["layers"][1]
assert m["brickLayers"] == [3] and (wall["x"], wall["y"]) == (0, 0)
w, h = m["gridW"], m["gridH"]
assert (wall["w"], wall["h"]) == (w*2, h*2)
print(w, h)
for i, cell in enumerate(m["grid"]):
    y, x = divmod(i, w)
    tile = wall["tiles"][y*2*wall["w"]+x*2]
    assert tile in {-1, 9, 657, 677, 679, 681, 682, 683, 709, 729, 731}
    assert (tile > 0) == (cell == 1) or tile == 9
    print(tile if cell == 1 else -1)
PY
    sha256sum "$level" | cut -d' ' -f1 >"$base.sha256"
done
