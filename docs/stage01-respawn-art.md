# Stage 1 respawn artwork

The original 15-frame `anim/respawn.png` at 64×64 with (32,32) pivot
remains the reference. New neutral dust artwork is packed at 4×, keeping
each frame inside the corresponding original visible bounds. The luminous
detail is retained as opacity, rather than carrying a dark opaque backing
over the sand. The atlas swells and fades instead of holding the last ring.
The decoded texture budget is 3.75 MiB (3840×256), loaded on first respawn.

This is gated to the verified original Stage 1 in Arcade. Other stages or
modes, and invalid or missing replacement art, use the previous atlas.
The native effect still runs at 20 frames per second with the existing
respawn location, invulnerability, sound and game rules. No flame texture,
light, enemy or hero sprite is replaced by this change.

Verify with the asset checks and the documented `-e scene combat` Native
Android fixture. For a matched capture of the old appearance, use
`assets.anim("respawn")` instead of `assets.stageRespawn(level, mode)` in
a disposable fixture, not in production.
