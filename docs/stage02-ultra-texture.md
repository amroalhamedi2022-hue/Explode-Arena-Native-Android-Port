# Stage 2 ultra-texture candidate

Source: `levels/lvl001.json`, SHA-256
`abccb9af7b4f8a6c6f46dff64e1f88a4bc694afd9d25d9867dc3aa33b528bd8a`.

| Asset | Game source and integration |
| --- | --- |
| Taupe compact earth and surface cracks | Original fixed layer 0; new 4× stage-wide raster, not a simple rescale |
| Limestone walls/pillars, rubble, fissures and dry trees | Fixed layers 1, 2, 3, 5, 6, 7; authored together and registered to original camera-independent canvas with wall row and column landmarks |
| Ochre destructible stones | Layer 4; original 2×2 tile signature 751/752/766/767, 65 cells. New transparent 128×128 sprite registered to the 16×16 cell. Never drawn in the static backdrop. |
| Contact and flame lighting | Reused 2D receiver/occluder renderer for this map only when its authored backdrop is available. Original flames, enemy art, doors, pickup/key art and HUD not replaced by this batch. |

The fixed RGB raster is 1056×1792 (7,569,408 bytes at ARGB_8888).
Runtime checks verify the level hash, exact scale, size budget, PNG MIME
and color-depth contract. Missing or stale art falls back to original
tiles. Collision, objects, route, score and camera are untouched.
