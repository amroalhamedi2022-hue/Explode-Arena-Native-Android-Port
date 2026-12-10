# Arcade stage 1: sand and limestone

`levels/hd/lvl000.png` is new fixed scenery authored against the complete stock
264 × 320 landscape, not an enlargement of the original pixels. The 1056 × 1280
image includes compacted sand, the three square outcrops, limestone walls, their
slate lower faces, and the existing gashes and edge fissures. One full-map image
keeps the composition and shadows continuous.

Reference: level 0 static stack, excluding brick layer 6. The source level JSON
fingerprint is stored with the image. Registration QA checks major wall crowns,
both openings and quiet lanes at the original logical scale. The source map,
collision grid, moving characters, destructible bricks, doors, items, effects
and controls are not part of the backdrop. All other level backdrops are stock.

## Destructible blocks

The gold/silver block is a second original reconstruction: chipped ochre ceramic,
aged bronze bracket corners and a cool steel inlay. Render the full cell as one
transparent 128 × 128 (8×) sprite, never four independent replacement tiles.

- Original identity: `lvl000.json` destructible layer 6; raw 8 px atlas tiles
  `751, 752, 766, 767` in row order (no flips). All 42 matching cells are
  destructible in the stock map. This identity, including offsets and the map
  SHA, is checked by `python3 tests/assets/check.py`.
- The draw hook uses the current native block render requests, including the
  existing blink if applicable. It does not add to or mutate the grid. Cleared
  cells expose the existing authored sand; unchanged fallback uses the four
  original tiles for every other signature and map.
- The file is an optional PNG with bounds checked before decode. Removing it
  presents the original blocks with the exact same code and fixed scenery.
