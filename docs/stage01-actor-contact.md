# Arcade Stage 1: contact shadows follow the original pose

The renderer reuses the selected animation and exact frame number. It
samples the lower opaque footprint at the original logical pixel centers,
so a transparent atlas margin or a lone unsupported pixel cannot drive
the shadow. Each living atlas's footprints are cached as small per-frame
values. The contact is anchored to the same snapped destination rectangle
as the visible sprite. Matte shade and its soft southeast falloff are
drawn only on the ground, clipped away from solid walls, crates and
closed doors. The clip is refreshed only when the arena's existing light
occlusion grid changes. A missing footprint uses the previous location
estimate and the same receiving mask.

The fighter's existing invulnerability blink hides its contact and
visible sprite together. Knockout, fire, bomb and static prop art and
lighting are unchanged. No changes to sprite bytes, pivots, color,
animation frame order, simulation timing, controls, map layout or
collision data. It is not hardware ray tracing. This pass is active only
where the existing Stage 1 Arena Light option is enabled.

Check with `python3 tests/assets/check.py`, `bash tests/logic/run.sh`,
and `bash tests/menu/run.sh`. Compare matched original renderer and
new renderer camera/pose in an Android SurfaceView. Exercise several
walking frames and the crawler's ground contact, and ensure that the
HUD, sprite interior and geometry are identical in matched captures.
