# Faithful animated menu accents

The small header prop and its fuse are visible pixellated strips at 6× native
menu size. Replace their artwork with new painted detail registered to the
original two 40×40 prop frames and eight 32×32 additive spark frames.

These are menu-only bitmaps. The visible prop silhouette, reflection states,
exact path functions, frame-index clocks, original time offsets, palette
energy and drawing order are unchanged. Each new spark's delivered color
energy is matched in all three channels to its own stock phase, and its
center remains within a quarter of an original logical pixel. There is no
new bloom strength or bright overlay over the labels. The original additive
layout and title art are intact. The pair falls back to original when either
new strip is invalid. No changes to the in-game bombs or approved flames.

Repack from authored transparent art with
`python3 tools/pack_faithful_menu_vfx.py bomb.png spark-4-by-2.png`
(Pillow, NumPy and SciPy). Check every frame with
`python3 tests/assets/check.py`. Existing menu and logic suites remain the
authority for animation timing and the game.
