# Stage 1 — girl gameplay artwork
| State | Original asset ID | Frame count | Replacement |
| --- | --- | ---: | --- |
| Idle (all facings) | `anim/girl_idx.png` | 32 | `anim/hd/arcade01/faithful-girl/girl.png` |
| Walk left | `anim/original_6_idx.png` | 8 | `anim/hd/arcade01/faithful-girl/original_6.png` |
| Walk right | `anim/original_7_idx.png` | 8 | `anim/hd/arcade01/faithful-girl/original_7.png` |
| Walk up | `anim/original_8_idx.png` | 8 | `anim/hd/arcade01/faithful-girl/original_8.png` |
| Walk down | `anim/original_9_idx.png` | 8 | `anim/hd/arcade01/faithful-girl/original_9.png` |
| Knockout | `anim/original_10_idx.png` | 16 | `anim/hd/arcade01/faithful-girl/original_10.png` |

The stills, opposing strides and 16 distinct knockout poses are newly painted, then fit to the stock pose masks, original material colors and 16×24 (8,12) pivot. Each pose is stored at 128×192. The atlas retains the existing frame indexes and animation timings. The HUD portrait reuses idle frame zero. Alternate costumes use the original player palette indices, not separate copies of the PNG files.

Routing requires the exact original Stage 1 Adventure map. If any strip is unreadable or the wrong size, the entire family falls back to stock. Bombs, flame, gameplay, other heroes and nonmatching stages are unchanged.

`python3 tools/pack_girl_painted_pose.py <painted-4x4-rgba-pose-board>` fits a new source board. `python3 tests/assets/check.py` verifies atlas counts, pivots, the per-frame opacity mask sampled at original texel centers, and per-frame average RGB error.

`python3 tools/pack_girl_knockout.py <painted-4x4-ko-rgba-board>` registers the 16 one-to-one knockout drawings in stock frame order, without changing the final hold or reappearance sequence.
