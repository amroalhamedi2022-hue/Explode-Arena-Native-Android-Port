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

## Actors, items and HUD

- Stage source SHA gates the art policy. Type 7 / variant 3 loads only the
  new 32-frame emerald patrol strip (`enemy_7` metadata; the stock Native
  display falls back to the same-layout `alien` atlas). Each painted frame
  was registered against its corresponding stock pose. At 4× this strip
  is 3072×96 RGBA (1.125 MiB decoded), below a 4096-wide texture ceiling.
  Original timing, 24×24 frame footprint, 12×12 pivot and palette identity
  remain; absent/invalid replacements use stock.
- Type 4 / variant 1 and the Adventure Worker/Skater/Girl/Fatman,
  key, both door orientations, planted/remote/kicked bomb and pickup
  families share identical original asset IDs; reuse the corresponding
  faithful art selectively, not the separate Stage 1 scenery or preview UI.
- Status HUD displays original-style portraits, icons and bitmap text,
  key IDs and life count. MENU, joystick, bomb and detonate hit regions
  keep the same Stage 2 touch geometry. Flame art and terrain are unchanged.
- Compare `-e scene stage02 -e art terrain` (terrain and light retained,
  prior actor/UI treatment) with `-e scene stage02 -e art candidate`.
  The fixture taps the actual Android bomb and MENU hit targets before
  retesting the same isolated key/gate route.
