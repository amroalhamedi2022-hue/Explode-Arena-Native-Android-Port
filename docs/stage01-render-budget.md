# Stage 1: shadow and actor-render work

The existing lighting artwork, intensity, contact placements and receiving
surfaces are unchanged. The shadow pass now skips contacts whose core and
penumbra, including an antialias margin, cannot intersect the Canvas clip.
This applies after the actual camera transform. Dynamic contacts for actors,
bombs, pickups and keys use a single shared clip instead of reapplying the
same floor path for every element. Colors, shadow draw order and fallback
behavior are preserved. The draw-only depth sort reuses its list and keeps
its original stable equal-height ordering.

To compare the renderer against its parent, use the same Native Android
visual fixture and `-e scene combined -e routeDelay 94` for both builds, with the faithful
Stage 1 artwork and light enabled for both (do not set `-e art stock`).
The ten checkpoint state hashes must match, and the ten corresponding
SurfaceView images should have identical decoded pixels. This is a visual
regression check; it is not a frame-rate or battery benchmark.
