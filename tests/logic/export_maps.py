"""Export the actual packaged grids and map objects for JVM gameplay tests."""
import json
from pathlib import Path

levels = Path("app/src/main/assets/levels")
for source in sorted(levels.glob("lvl*.json")):
    data = json.loads(source.read_text())
    index = int(source.stem[3:])
    print(index, data["gridW"], data["gridH"], data.get("bonusChance", 59), len(data["objects"]))
    print(*data["grid"])
    for item in data["objects"]:
        print(item["kind"], item["x"], item["y"], item.get("key", 0),
              int(bool(item.get("exit", 0))), item.get("id", 0), item.get("enemyType", 7),
              item.get("enemyVariant", 0), item.get("enemyController", 0),
              int(bool(item.get("enemyResetPosition", False))))
