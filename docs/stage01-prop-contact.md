# Stage 1 live contact shadows

Bomb, pickup and key contact shadows use the same floor receiver as the
character shadows. The receiver already follows the current collision cells
and closed gate state for visual occlusion. These small contact shadows may
fall onto adjacent free floor, not into stone, intact breakable blocks or
a closed doorway. The support shadows for walls, bricks and gate posts use
their prior render path. The existing light/fuse field and flame sprites
are untouched; cast shadows do not change game state or collide with actors.

To compare in a disposable visual fixture, run the Native Android SurfaceView
at 1200×1920. Plant the real bomb beside wall cell (12,12) and put a visible
range pickup beside brick cell (14,14), then freeze simulation for capture.
For the gate, compare a bomb at (8,9) with the original gate at (8,10)
closed and open. For each state, capture once with the new prop clipping
and once with only that clipping bypassed. Compare like states at identical
camera/clock values; expect changes only inside covered cells, no changes
to visible sand or HUD, and none inside the open passage.
