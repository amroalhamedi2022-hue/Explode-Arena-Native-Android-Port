# Stage 1: original status graphics and Android thumb cap

The original icon anchors, dimensions, frame zero, text, letter progress,
lives and counters remain unchanged. Capacity and range now use exactly the
existing authored Stage 1 overlays for stock identities `bomb_cross` and
`bonus_fire_normal`, not new symbols. The default worker's status portrait
reuses frame zero of the existing original-registered standing atlas. Other
heroes and alternate worker palettes retain their stock portrait.
All three carry the existing validated-pack fallback; no duplicated sprite
sheets or new game asset IDs.

A single new painted rubber texture adds subtle depth inside the original
Android analog thumb circle. The outer ring, cap position and radius, color
feedback, drag behavior, touch bounds and disabled/absent-asset fallback
remain the same. The art is a filtered 256px square decoded only for this
stage; transparent outside the cap, and 256 KiB RGBA decoded. It is not
a new touch deck or a new design for the original gameplay HUD.

Verify with `python3 tests/assets/check.py`, `bash tests/logic/run.sh`,
and `bash tests/menu/run.sh`. For render comparison, capture the same stage
state and original camera before and after; drag and let go on the same
touch surface, then confirm the cap recenters. Bomb placement and DETONATE
remain separate controls and their visuals/logic are unchanged.
