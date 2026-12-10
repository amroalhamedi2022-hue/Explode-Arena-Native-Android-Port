# Faithful hero-selection portraits

Four separately painted portraits replace the original 1× menu cutouts,
not the movement sprites. Exact original poses and logical bounds come from
`art_worker_idx`, `art_girl_idx`, `art_fatman_idx`, and `art_skater_idx`
in the existing animation assets. The authored art is registered onto
the existing silhouettes; its RGB comes from the new paintings.

The same hero slots, palette swatches, shadows for unselected figures,
label positions and touch boundaries are used. The original red clothing
and cyan clothing ramps drive alternate colors without changing skin or
neutral pixels. The six-density four-portrait set falls back to all stock
art if any portrait is unavailable or has invalid packed dimensions.
Variant memory is limited to eight cached bitmaps. The title design, map
art, in-game character animation, fire, audio and gameplay are unchanged.

Prepare assets with `python3 tools/pack_faithful_hero_portraits.py
worker.png girl.png fatman.png skater.png` using PNGs with transparent alpha,
Pillow, NumPy and SciPy. Run `python3 tests/assets/check.py` to verify position
and shape, `bash tests/menu/run.sh` to exercise palette roles, and
`bash tests/logic/run.sh` for the rest of the existing regressions.
