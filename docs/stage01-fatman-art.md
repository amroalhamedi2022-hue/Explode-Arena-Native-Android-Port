# Stage 1: Fatman HD sprite registry

| State | Indexed stock source in `anim/` | New strip in `anim/hd/arcade01/faithful-fatman/` | Count |
|---|---|---|---:|
| Idle | `fatman_idx.png` | `fatman.png` | 32 |
| Left | `original_12_idx.png` | `original_12.png` | 8 |
| Right | `original_13_idx.png` | `original_13.png` | 8 |
| Up | `original_14_idx.png` | `original_14.png` | 8 |
| Down | `original_15_idx.png` | `original_15.png` | 8 |
| Knockout | `original_16_idx.png` | `original_16.png` | 16 |

Repainted 8× strips keep the original 16×24 living footprint, 32×24 knockout footprint, centered horizontal anchor and y=12 pivot. The existing clip schedule, stage and gameplay are not modified. The HUD portrait draws the same atlas as the arena. Other stages and modes use the original sprite path; the selected Stage 1 family is all-or-nothing. Original player palette rows apply to the painted strips without distributing duplicate PNGs.

Authoring: `python3 tools/pack_fatman_painted_pose.py living.png knockout.png` with two separately painted 4×4 RGBA pose boards. Asset contracts: `python3 tests/assets/check.py`.
