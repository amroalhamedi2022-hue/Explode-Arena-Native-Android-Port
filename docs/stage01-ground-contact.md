# Arcade stage 1: loose masonry and gate grounding

The replacement for layer 6 tiles `751,752,766,767` is newly painted ochre
stone with a slate inset. The 8× asset remains a single draw for each of the
42 registered cells and retains the original logical silhouette, size and
position. Packing used the generated asset's main solid component, normalized
to the stock alpha footprint, aligned the slate center to the stock cell,
and constrained the light-tan/highlight values to the existing palette
gate. No original colors are copied into this replacement.

Previously the soft ground pass treated movable props as full square
obstructions, so a partially transparent block cast a square shadow and
opening a door removed all its ground contact. The fixed wall pass now
stays static; breakable blocks and both gate posts get small southeast
penumbras at their visible footing before the prop and fire draw.
The leaf contact goes away when open, while both post contacts remain.
A prop cannot shade hard wall cells through the receiver clip.
The brick and contact share one presentation predicate so a destroyed or
blink-hidden brick cannot leave its prop shadow on the sand.
There are no new shadow textures, render targets, or simulation dependencies on
the visual layer. With Arena Light off, no new contact pass is used.

The light ray occluders, emitter math and color grade, approved fire strips,
all map geometry, collisions, timers, input and HUD are unchanged.
Stage 1 remains the only map opted into this render pass.

Tests: `python3 tests/assets/check.py`, `bash tests/logic/run.sh`,
`bash tests/menu/run.sh`. Compare at matched Stage 1 camera in the native
Android SurfaceView, then place a bomb next to a block and check its footing
disappears along with it when the blast ends. Also compare a closed and open
gate to ensure the posts retain contact but the aperture does not.
