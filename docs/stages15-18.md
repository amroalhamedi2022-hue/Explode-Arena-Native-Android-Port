# Adventure stages 15–18

The static backgrounds are rendered from the original fixed wall layer and grid. Each pressure wall, relay and column uses its original tile family. The tread plate, bevels, fasteners, edge wear and contact shadows are procedural. The art does not include gates, actors, breakables or pickups.

| Stage | Map ID | RGB pixels | Dynamic stones | Gates |
| --- | --- | --- | --- | --- |
| 15 | 014 | 1632 × 1632 | 51 | 3 |
| 16 | 015 | 1632 × 1632 | 58 | 1 |
| 17 | 016 | 1632 × 2304 | 90 | 2 |
| 18 | 017 | 1632 × 1632 | 42 | 1 |

The source density is 6×. The existing loader can decode at 3× under memory pressure. Each map has a SHA-256 binding to its level JSON. If that binding fails the original map remains available. Reflections on the exposed metal edges sample the same occluded light field as the rest of the level. The contact shadow and illumination passes are visual only.

The large green runner has an independently drawn 4× atlas with 32 poses and the existing 32 × 36 frame size and (16,18) anchor. The alias is limited to creature 8 variant 3 using the original alien_big atlas on these registered maps. The original movement tables still select each frame. The stock art remains the fallback.

## Reproduction

Use a JDK with java.desktop, Python 3 and sha256sum. From the repository root, run

```sh
bash tools/render_foundry.sh
java -Djava.awt.headless=true tools/RunnerArt.java app/src/main/assets/anim/hd/arcade15/enemy_8-variant3.png
python3 tests/assets/check.py
bash tests/logic/run.sh
bash tests/menu/run.sh
```

The Android visual fixture accepts stage15, stage16, stage17 and stage18. Compare equivalent stock and candidate runs, including the Spawn, Encounter, Blast, RouteStart, Key and Finish frames where present. The route fixture removes enemies after the live encounter to isolate navigation and key collection. Review the live encounter separately. The tests cannot approve materials or certify physical frame pacing.
