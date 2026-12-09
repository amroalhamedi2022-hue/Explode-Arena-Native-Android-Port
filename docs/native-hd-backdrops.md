# Native Android whole-map artwork

A backdrop replaces only the combined fixed scenery of one map: its terrain,
walls and static decorations. It does not replace the collision grid, live
bricks, doors, players, items, bombs, effects or HUD. Never paint these dynamic
entities into a backdrop. Existing draw order and collision remain unchanged.

For a level ID of 0, prepare an opaque RGB PNG at
`app/src/main/assets/levels/hd/lvl000.png` and one lowercase SHA-256 line at
`app/src/main/assets/levels/hd/lvl000.sha256`. This is the digest of the exact
`levels/lvl000.json` the artist used. Keep the same aspect ratio and a uniform
integer 2×, 3×, or 4× scale. Stage 1 is logically 264×320, so 4× is 1056×1280.
Maximum edge 4096; one bitmap may occupy at most 16 MiB decoded RGBA memory.
Missing, stale, oversize or invalid files use the original static drawing.

Export a private placement reference (Pillow required):

```sh
python3 tools/export_static_arena_reference.py 0 ../private-stage-01-reference
```

This composes the same ordered static layers and exports a separate collision
guide, not a screenshot. Treat both as private original-source references.
Use new artwork, preserving the location and silhouette of every fixed
obstacle. Do not publish the raw reference. To accept an authored backdrop,
check actual in-app images at the same camera position, walk the adjacent cells,
destroy nearby bricks, and check the join and readability across the full map.
