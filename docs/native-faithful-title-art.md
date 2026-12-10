# Native faithful title artwork

Art direction follows the running original title, not a redesigned screen.
The violet/indigo backdrop, red/gold logo, and dark menu prop are authored
reconstructions, not upscaled stock tiles. New artwork is registered onto
the original layer bounds at four times the logical resolution.

| Asset | Stock resource / layer | Original bounds | Use |
| --- | --- | --- | --- |
| sky.png | menu010 layer 0, menu003 layer 0 | 176×208, x=0 y=0 | title and hero/Arcade path |
| logo.png | menu010 layer 1 | 176×64, x=-1 y=2 | title only |
| bomb.png | menu010 layer 3, menu003 layer 3 | 176×216, x=-2 y=31 or x=-3 y=52 | same atlas, original placements |

Stock definitions are checksum-guarded. The complete pack falls back on
missing/invalid images and per screen if that original layer changes. The
original bitmap menu text, overlays, backdrop order, additive fuse light and
its motion/pop timings, touch positions, menu transitions, audio and all
gameplay art remain untouched. The original light is still added at runtime.
HD layers render directly on the native canvas, not through the stock 176×208
intermediate. All other menu resources remain unchanged.

Verify dimensions, alpha registration, silhouettes and decoded texture budget
with `python3 tests/assets/check.py` and logic/menus with
`bash tests/logic/run.sh` / `bash tests/menu/run.sh`. For the actual renderer,
open the title, tap Single Player and Proceed, then enter Arcade. The art is
not an offline background screenshot and cannot replace the selectable UI.
