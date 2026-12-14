# Arena 22 material pass

The sixteen generated medallions in tools/art/rewards.png follow the existing record order. The bottom row spells LIFE. ArenaSymbols samples each medallion through an antialiased disk, leaves a filtering gutter and textures both orb strips with matching grain. The large source atlas stays outside Android assets.

FirePlumes uses periodic multi-scale turbulence with a separate interior warp per segment. Border displacement vanishes at joins. The seven 28-frame strips retain their 128-pixel cells and existing 700 ms timeline.

Regenerate the committed sheets from the repository root with JDK 17 or newer.

```sh
java tools/ArenaSymbols.java app/src/main/assets/anim/hd/arena-symbols.png
java tools/FirePlumes.java app/src/main/assets/anim/hd/arcade01/plumes
python3 tests/assets/check.py
```

SurfaceBake now lights local grain slopes and depressions, adds smaller ripples to water, and applies brushed metal and a travelling glint to the existing key strip. All additional shading is offline. No map data, hit tests, item effects or runtime timing changed. To exercise all 41 registered backdrops, obstacle variants and the six key frames without packaging Android, use a fresh output directory outside the repository.

```sh
java -Xmx768m tools/SurfaceBake.java app/src/main/assets ../arena22-output tools/art
```
