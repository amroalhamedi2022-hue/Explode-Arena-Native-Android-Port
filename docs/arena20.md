# Arena 20 — terrain and contact pass

The owner wants distinct natural materials across Adventure and Battle, consistent
placement, and an APK playable independently of earlier trials. Keep changes to
static art separate from the original map data and timing.

The JDK 17 build step `bakeArenaSurfaces` generates the asset directory used by
both APK variants. Its inputs are the original assets, the two material sheets
under tools/art and SurfaceBake.java. It leaves the original source files intact.
The new detail atlas was generated for this project. It contains grass, earth,
rock and brushed steel. These are illustrated materials, not actual scans.

The register uses the level SHA-256 and logical dimensions. Stages use 6x except
the meadow gate (index 3), which stays on its measured 4x raster. Only static
walls contribute to baked shading. Regrowing obstacles are selected by the same
world coordinates each time. All four variants fall back together if incomplete.

To inspect an exported build with Pillow installed, run
`python3 tools/check_surface_pack.py /path/to/game.apk`. This checks decoded
sizes, the source hashes, full-resolution silhouette masks of all 44 variants,
and Android audio compression. It does not test touchscreen or network play.

For a standalone JDK build from the project root, pass a fresh output directory
outside the source tree to the baker, then package that directory as assets.

```sh
java -Djava.awt.headless=true -Xmx768m tools/SurfaceBake.java app/src/main/assets /tmp/arena20-assets tools/art
```
