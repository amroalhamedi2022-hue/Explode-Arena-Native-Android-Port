# Stage 1 worker art, original native sprite registration

The faithful Stage 1 pack is separate from the earlier preview redesign. The
default worker is drawn at the original 16×24 logical size with pivot (8,12).
Its 32 standing poses, 32 walking poses and 11 knockout frames are rendered
from 8× RGBA strips. OriginalCharacterMotion, atlas order, 32 Hz timing,
camera, camera tracking, movement, hit areas and original palette definitions
are untouched. The loader uses all three strips together or falls back to
stock. Alternate palettes, characters, arenas and modes fall back to stock.

The artwork was made from two generated sources: a square four-material
painting (red cap canvas, cyan worker cloth, black trousers/leather, soot)
and four painted views derived from the original actor reference. The
paintings are used as lighting and material detail, not as replacement
geometry. Registration via `tools/pack_faithful_worker.py` maps them to the
stock per-frame style and silhouette, smooths subpixel edges and preserves
original pixel-center coverage. `tests/assets/check.py` verifies all frames,
RGBA size, original logical silhouettes and visible palette balance.

The sources are retained as authoring references outside the runtime package;
no downloaded artwork or original game archives are needed by the packer.
