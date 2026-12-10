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

## Gates and collectible keys

Stage 1's paired gate orientations have newly drawn aged-bronze leaves and
stone posts, with separately authored closed, halfway and open poses. The
redrawn brass key reuses the original six-frame brightness rhythm (from the
stock frames' relative luminance), without shifting its silhouette. Sheets
use clean transparency, cardinal gate orientation, and no background plate.
The sprites keep the original resource identities and metadata:

- `door_h`, `door_v`: three 24 × 24 logical frames, anchor (12, 12).
- `key`: six 16 × 16 logical frames, anchor (8, 8).
- Both the level identity and the SHA binding must match before these 8×
  sheets can be selected. The cache is separate from stock/shared animations.
  Removing an authored PNG falls back to that exact original sprite.

This is a render substitution only. Directions, pickup eligibility, opening
time and blocking behavior still come from the original port's Game rules.
The other stages are unmodified.

## Explosion and brick dust

Stage 1's seven flame shapes (center, two through-strands, four end caps)
now use newly illustrated ignition, golden peak, ember and smoke poses.
Brick collapse has its own authored sand/ash billows and fragments. The
poses are packed into the existing 14-frame flames and 20-frame brick
smoke strips, using each stock frame's logical envelope and anchor.
Pose assembly interpolates premultiplied alpha to retain clear, continuous
edges as the flames spread and fade. At the center, the authored strands
continue underneath the radial blast so neighboring cells do not leave
visible gaps. No artwork is drawn from the stock pixels. No baked floor rectangle, dynamic lighting, or gameplay zone change.

These effects use 4× sheets (64 × 64 fire frames; 128 × 128 brick dust
frames). The widest strip is 2560 px, and the eight decoded textures
total less than 3 MiB at RGBA8. The original animated flash/shockwave,
bomb timing, cell coverage, brick destruction, scoring, and other stages
are not modified. The same level hash and missing-asset fallback protect
the original effect behavior.

## Arcade control deck and live status

The first stage now pairs its sand/bronze scene with an authored bronze
joystick socket, separate textured thumb cap, and a distinct action plate.
The three transparent 256 × 256 cutouts add 768 KiB of decoded RGBA. The
actual cap still follows the owning finger, preserves deadzone and throw,
and lights the selected cardinal direction. Bomb and remote action input
remain independent of the joystick pointer.

The text uses native type rather than scaling the stock bitmap font. Lives,
keys, score, LIFE letters, bomb capacity, range, and speed are still live
game values. Pause and resume use their displayed hit boxes and the same
pause/leave logic. No changes to the camera, sound, rules or movement.
The stage checksum selects the skin. Other maps, incomplete art packs,
and heights where the layout cannot fit fall back to the stock deck.
HUD geometry tests cover ten screen sizes, including compact screens,
tablets and short landscape surfaces, with and without remote controls.

## Default worker: idle and four-direction locomotion

The red-helmet, teal-jacket worker uses newly authored transparent art in
Arcade stage 1 at palette slot 0. The original indexed PNGs are untouched.

| Original asset identity | Replacement under `anim/hd/arcade01/worker/` | Frames |
| --- | --- | --- |
| `anim/worker_idx.png` | `worker.png` | Four idle sequences of eight frames |
| `anim/original_1_idx.png` | `original_1.png` | Four walk sequences of eight frames |

Within each strip, frames 0–7 face east, 8–15 south, 16–23 west,
and 24–31 north. Existing original clip ranges, timing, render depth,
pixel-space pivot (8, 12), and 16 × 24 logical draw area remain unchanged.
The 6× cutouts use the hero's helmet as the visual center through each gait
cycle; their feet rest on a consistent ground line. Both sheets are decoded
only on the matching map, mode and palette. They total 3.375 MiB decoded.
If one sheet is missing or invalid, both states use original sprites.
Other costumes, color variants, maps, menus and the death clip remain stock.

Verification: `python3 tests/assets/check.py` checks both strip contracts.
Game simulation and original frame-command timing are unchanged; neither
palette selection nor gameplay sprites in other modes are affected.

## Live crawlers and the worker knockout

Stage 1 contains four objects of type 66, all creature record 4,
palette variant 1. Its four-direction locomotion is newly drawn against
the shipped green inchworm reference (legacy `worm.png` fallback).
The art is registered to `enemy_4` (original animation resource 19),
not substituted globally for either `worm` or another creature.
The 32 authored frames preserve the 16 × 16 envelope, (8, 8) pivot,
rendered Y offset, and normal pathing and gait timing.

For the default red/teal worker, `worker/death.png` replaces the shared
palette-indexed `death` clip only when the new worker motion pack is
active. It retains the 11-frame sequence and (8, 12) pivot. The figure
recoils and disintegrates into a low charcoal pile instead of displaying a
flat black silhouette. Knockout detection, loss of a life, invulnerability,
respawn and sound are unchanged. The enemy knockouts still use the existing
effects; the worker knockout does not affect other costumes or modes.

Both atlases are 6× transparent sprites. Their decoded footprints total
`1,787,904` bytes. Missing or malformed HD files fall back to stock.

## Collectible items and LIFE letters

The first Arcade stage has eight newly authored pickup strips (36 frames):
capacity/token `bonus_bomb`, amber range `bonus_fire_normal`, speed
`bonus_speed`, ruby super-range `bonus_fire`, green-plus remote
`bomb_cross`, sweep-line kick `bomb_kick`, spinning mystery
`bonus_random`, and the four fixed L/I/F/E frames in `bonus_life`.
The mystery icon stays generic for all six temporary outcomes, rather than
spoiling the random effect. The original draw footprints and pivots
remain 16×16 at (8,8), except the existing 16×24 mystery at (8,12).
The new 6× pack keeps the native six-frame-per-second animation clock
and derives the mystery turn and small pulse offsets from the stock frame
envelopes. No stock pixels are used in the replacement artwork.

A stage-checksum-gated pickup cache avoids modifying `bomb_cross` and
`bomb_kick` used for deployed bombs. Removing an authored file gives
exact stock fallback for that icon. Other maps and modes are unchanged.
Pack size: 1,622,016 bytes decoded. No effect weights, timers, hidden
interval, collection rules, score, life cap, placement, or sound changes.

## Deployed special bombs and the crawler defeat effect

These three authored 6× strips are separate from the pickups. The stage
checksum and Arcade mode gate all three. The actual remote bomb uses a
green mark and unlit wick (three frames); a bomb sliding after a kick uses
two distinct motion poses. Their original 16×16 logical rectangle,
(8,8) anchor, draw position, and animation clock are unchanged. Other
bombs, pickup art, fuse, impact, slide travel and stopping rules are
unchanged. Missing strips fall back individually.

The Stage 1 variant-1 crawler's existing 13-frame defeat puff is
repainted from flash through layered white dust to wisps. It uses the
existing 24×24 rectangle, (12,12) pivot, 20 fps clock and cleanup. This
is a visual replacement of the port's fallback puff, NOT a claim about
the unverified original enemy palette or atlas sequence. Verified
type-8 death animation and all other creatures keep their prior path.

## Faithful revision: original design and arena lighting

The redesigned actor, HUD and foreground artwork above are archived
comparison experiments, not the default game's art direction. Native
default rendering restores the original HUD layout/type, indexed character
silhouettes and palettes, stock item and flame art and fixed clipping/order.
The existing Stage 1 ground and stone backdrop stays: it was the part of
the previous visual pass closest to the requested direction. The upgraded
Android joystick behavior and verified engine work are unchanged.

The **Arena Light** setting in Options controls a draw-only Stage 1
pass. It traces short software 2D grid rays to a world-space low-resolution
light buffer; live walls/bricks and closed gates block light. Warm falloff
from exposed burning fuses and blast centers is filtered and composited
behind the stock sprite silhouettes. Layered soft shadows ground fighters,
creatures, and bombs. Nothing lights the HUD or changes game logic. This
is neither hardware ray tracing nor a full-screen HDR post-process.
With lighting off the unchanged original-sprite drawing path is used.

## Faithful fire family

The default, non-redesign Stage 1 now uses a separate seven-piece HD flame
family. Four newly painted thermal materials (white-hot ignition, gold
peak, orange embers and charcoal ash) are phase-matched and mapped inside
the 98 stock per-frame silhouette envelopes. All chart positions and hard
edges measured at logical pixel centers match the stock 16×16 source;
only the subpixel edges are softened. Shared phase material has periodic
edges so neighboring pieces share the same color where they touch. No
stock RGB fire pattern is reused, and the rejected stylized fire family
is not loaded by default.

The 6× pack preserves pivot (8,8), frame numbering, physical extent,
lifespan .7 s, and the native effect/occlusion path. Sprite selection is
bound to Stage 1's original level checksum. Its seven parts load atomically;
missing or invalid art uses the stock seven-piece family, rather than
creating mixed joins. Decoded footprint is 3,612,672 bytes. Stage 1
brick destruction smoke and all other stages still use their stock art.

### Palette-locked fire revision

The later 8× texture pack replaces the 6× faithful fire assets. Painted
thermal material is calibrated independently against the palette of
the *same original frame*, before rendering. CI checks each of the 98
frames for stock logical coverage and at most one RGB level of
per-channel mean error in the opaque body. This prevents cream or
yellow-white art drifting into an orange ember frame. The new image
detail inside each envelope is retained; no pixel-stretched stock
color pattern is used as the output.

The software glow uses a reduced central emitter and smaller fading
emitters along the arms, on the existing occluding light map behind
sprites. Maximum blending caps overlaps; it is a restrained local bloom,
not full-screen post-processing or hardware ray tracing. Off still
renders the same flame color and silhouette. Same simulation and same
stock all-or-none compatibility fallback. Decoded art budget 6,422,528 B.
