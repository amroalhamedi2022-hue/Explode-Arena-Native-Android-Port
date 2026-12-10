# Arcade stage 1: original-template icons

This is a stage-bound graphics change only. Asset selection checks Arcade,
logical stage 0 and the exact original map hash. No gameplay rules, action
rectangles, texture/animation pivots, animation clocks, HUD strings, text
advances, or world positions are changed.

* The key, normal bomb (arena and touch action), bomb pickup, two fire-level
  pickups, speed, LIFE, remote/kick pickups, and rotating mystery pickup are
  newly authored from stock visual references, not enlarged stock texture.
* Original frame counts, bounds and anchors remain. Each authored phase is
  fitted to its original tight frame box with cleaned transparency and
  calibrated to the corresponding original phase's mean RGB; the checked
  logical silhouette overlap is at least 75%. Key, normal fire, super fire
  and bomb frames use the authored body at different original frame poses
  and grades. LIFE (four letters), speed (four counts) and mystery (sixteen
  rotations) use different authored images for each phase.
* Remote and kick pickups are separate from deployed versions. Every icon
  in the family falls back together if one strip is missing or malformed.
* The original stock HUD glyph contours are reconstructed at 4× density.
  Their measurements and baselines are untouched. The Android joystick,
  original menu layout and button hit areas are unchanged.

`python3 tests/assets/check.py` validates the sprite/frame contracts,
45 frame silhouettes and palettes, and 96 original HUD glyphs.

