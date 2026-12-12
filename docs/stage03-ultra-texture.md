# Stage 3: limestone fort and industrial landing

The new 4× Stage 3 artwork is painted from Stage 3's **own** registered
384×512 stock tile plate, not copied from Stage 2. It retains all original
wall breaks, the lower-right pillar grid, fissures and stone shadows, and
the small slate-and-steel zone in the upper right. The fixed RGB PNG is
1536×2048 and uses 12 MiB decoded ARGB within the 16 MiB per-map limit.
Binding the raster to the exact source level SHA preserves the
stock fallback if the art or map revision is unavailable.

All 188 destructible blocks in original layer 3 have the exact same
751/752/766/767 signature as the Stage 2 material. Reuse the existing 8×
strip by asset identity, not by a map appearance guess. The four keys
and four doors, familiar enemy type 4 / variant 1 and type 7 / variant 3
and Arcade controls also reuse matching identities. The renderer reuses
optional 2D receiver lighting and contact shadows; no change to the
terrain/collision data, mechanics, fire sprite timing, or Stage 1/2 art.

Verify in the Android visual fixture with
`-e scene stage03 -e art stock|candidate`. Stock disables only authored
resources in the temporary fixture. The opening keeps all 20 original
enemies and uses the actual Android bomb and pause hitboxes. The separate
deterministic route isolates enemies while traversing original collision,
clearing destructibles with actual fuses and opening the exit using the
original keys. Stage 3 has two copies of key 3; a legal route need not
consume the redundant copy. The landing is captured before the result overlay.
This is a matched render and progression check, not a full live-combat
run or a device performance benchmark.
