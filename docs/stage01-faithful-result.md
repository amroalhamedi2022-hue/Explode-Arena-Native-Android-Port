# Native Android Stage 1 clear screen

The result trophy is a newly painted gold cup atlas, not a resample of the
original. Its reference is the existing `anim/trophy.png` art and
`anim/meta.json` entry. Each authored pose was alpha-trimmed and placed into
the exact stock frame rectangle inside the original 64×80 canvas. All four
frame offsets, the (32,40) pivot, display bounds and existing six-frame-per-second
selector stay unchanged. The 8× atlas decodes to 5 MiB and is loaded lazily
only when a winning result needs it.

The Arcade Stage 1 clear screen uses the same original-style lettering as the
Stage 1 HUD and pause screen. The two Android touch actions keep their wording,
centers, original hit rectangles and callbacks. The art only applies to the
checksum-bound original first map in Arcade, and the whole clear-screen pass
falls back if the art is absent or invalid. Losses, Battle trophies and later
stages keep their prior presentation. The title, arena, fire, input, game
simulation, state transitions and progression are not changed.

Run `python3 tests/assets/check.py`, `bash tests/logic/run.sh` and
`bash tests/menu/run.sh`. Use the private Android fixture described in
[`tests/android-visual/README.md`](../tests/android-visual/README.md) to
capture the actual clear screen after routing from the original spawn through
both gates. To compare stock and painted results without changing the game
state, return null from `stageResultTrophy` in a separate fixture build.
