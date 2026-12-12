# Stage 4: blue-stone hall and woodland meadow

The freshly painted Stage 4 fixed backdrop was registered to the original
392×320 tile plate. It retains the blue wall bands, open hall, oak
floor inset and blue inlays, gate/opening coordinates, and the original
forest/skirting outline. The 1568×1280 RGB PNG needs 7.66 MiB of decoded
ARGB memory. Its SHA sidecar ties it to the unchanged level revision.
Like earlier stages, the non-HDR contact lighting is optional.

Two original destructible signatures in layer 6 have independent
transparent 8× art: 219/220/229/230 (32 blue sunstones) and
558/559/574/575 (28 fieldstones). If either sprite is absent or invalid,
the material set reverts to stock; no cell classification or collision
is replaced by a graphic.

The type 5 variant 1 worm and type 10 variant 1 beetle have 32 plus 16
new 8× directional poses with the original anchors and cycle. Type 9
variant 3 shares exactly the stock Native `alien` fallback atlas and
metadata of type 7, so reuses only that matching painted frame sheet
when the stock fallback is indeed `alien`; type 9 keeps its own original
animation selection/timing, behavior, and sound. Character, bomb, keys,
door and HUD assets use already staged exact shared identities.

The Android visual fixture (`-e scene stage04 -e art stock|candidate`)
runs a live opening with all six original enemies, then the isolated
route to test both keys, doors, a hall capture and the finish.
