# Stage 1: painted Worker and Skater in all original costumes

The original nine palette choices now apply to the painted Worker and Skater
standing, movement, knockout, and status portrait on Arcade Stage 1. Slot
zero uses the exact existing assets. The original per-frame indexed sheet
is an identity map only: it tells the renderer where the helmet and costume
materials are, but supplies no color image. Pixels retaining an original
material color pass through unchanged; changed colors use that outfit's
original palette entry plus bounded tonal detail from the painted artwork.
Bilinear material weights remain inside each frame, and alpha is unchanged.

Each alternate outfit needs no extra files in the APK. One lazily prepared
alternate character pack is retained, at most 7.04 MiB decoded for the
32+32+11 frames. The two base asset packs and normal original resource
fallback remain as before. A failed indexed strip makes the complete
alternate pack fall back to stock. Other characters, modes and stages
remain unchanged. No changes to input, simulation, HUD layout, ordinary
palette menus or flame artwork. This is texture integration, not a new art style.

Verify with the host asset and logic suites and on Native Android: select
alternate colors for Worker and Skater in the existing selector; match a
stock-vs-painted frame and test the original color and atlas geometry through
idle and movement. No physical performance claim.
