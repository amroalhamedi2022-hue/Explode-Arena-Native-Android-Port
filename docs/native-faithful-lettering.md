# Faithful menu and Stage 1 lettering

The original hand-drawn letter silhouettes, dimensions, advances, spacings,
positions, gold selection, pink choices and cyan headings stay the authority.
The new four-density raster atlases trace the letter face and outline
separately, shade the redrawn relief, and incorporate fine material detail
from the authored title's gold artwork. No modern system font, fixed text
image, new buttons, control changes, or gameplay changes.

The visible layout is still in the stock bitmap metadata. A compact sidecar
contains source positions only. Missing, malformed or clipped art falls back
to stock. Atlas padding prevents sampling adjacent letters. The six compact
atlases have a combined decoded budget under 7 MiB. Stage 1 uses its own
HUD, pause and result artwork. Battle HUD and other gameplay stages use the
unchanged graphics path.

Regenerate with `python3 tools/pack_faithful_menu_type.py` (Pillow, NumPy,
SciPy). Check every packed glyph slot at original scale with
`python3 tests/assets/check.py`; then run `bash tests/logic/run.sh` and
`bash tests/menu/run.sh`. For real native review, compare the original and
new letters on the same HD title backdrop and navigate through hero, modes,
and Stage 1 pause/resume. No changed artwork in the world or fire.
