# Stage 1 worker art, original native sprite registration

The default worker is still drawn at the original 16×24 logical size and
(8,12) pivot. Its 32 standing poses, 32 walking poses and 11 knockout
frames use 8× RGBA. OriginalCharacterMotion, atlas order, 32 Hz timing,
camera, movement, hit areas and original palette definitions are unchanged.
The loader uses all three strips together or falls back to stock.
Alternate palettes, characters, arenas and modes still use stock art.

The revision replaces the earlier cloth-swatch method with painted figures
in a 4×4 sheet based on the original idle and walking poses. A separate
4×3 knockout sheet follows the original 11 silhouette/ash phases. The
adult work jacket, flat cap, black boots, overhead perspective and original
poses were used as source blueprints, not reinterpreted as a new design.
The authors' sheets are artwork references, not bundled runtime files.

`tools/pack_faithful_worker.py poses.png knockout.png` maps the authored
figures' cap, chest, sleeve and leg details per direction to the original
logical silhouettes, preserving the stock coverage at pixel centers.
The complete artwork is spatially remapped and palette-graded rather
than using new cloth swatches or magnifying the original pixels.

`tests/assets/check.py` verifies all 75 silhouettes and palettes and the
shared arena registrations. No gameplay resources have changed.

## Continuous pose painting revision

`tools/pack_worker_painted_pose.py painted.png 0 8 12` registers a newly
painted 4×4 full-pose sheet, after correcting three east-facing guide
views. Painted cap baseline, jacket waist, and boot landmarks set the
internal material geometry. Interpolating a constrained continuous
coverage field produces clean, fractional edges, while every original
logical pixel center retains its original inside/outside flag. Cloth
shapes, seams, and lighting come from the full authored pose, with
restrained palette grading and subpixel transitions between materials.
The original 11-frame knockout effect remains unchanged from the last
verified full art pack. Gameplay mappings, art pivots and dimensions did
not change.
