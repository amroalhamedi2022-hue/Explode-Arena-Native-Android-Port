# Stage 1 remote bomb marker during a kick

In the faithful first Arcade stage, a remote bomb keeps its existing green
marker and unlit wick while moving. The former renderer always selected
the timed rolling art as soon as any bomb was kicked. This could make
the same armed remote look like a regular fused bomb until it stopped.

Only the sprite selection changes. The position still follows the exact
slide path, with the same hitbox, timing, owner, controls, fire and sound.
Regular kicked bombs keep their previous rolling strip; other stages,
preview art, and Battle keep their prior selection rules. The Stage 1
marker uses the existing registered remote artwork, not a new overlay.
