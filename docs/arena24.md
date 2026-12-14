# Arena 24 — character motion and ground response

The four player costumes have new offline Cycles renders derived from the project's portrait references. Each 4096 × 384 sheet contains two rows of 32 poses. The idle row and stride row use right, front, left, back in groups of eight. OriginalCharacterMotion still chooses directions, poses, waits and repetitions. The separate movement IDs for Girl and Fatman take their offset from their matching idle clip. Player colors come from the existing two costume ramps. The previous knockout sequences remain in use.

Green variant 3 now uses an armored creature for types 6, 7 and 9, and a larger spined creature for type 8. Both have 32 poses and retain their own metadata, logical sizes, motion rules and controllers. Other creature families keep their existing art.

Recreate these six transparent PNG files with Blender 4.3 in the repository root.

```sh
blender -b -t 7 -P tools/Cast.py -- worker girl skater fatman predator brute
```

The app loads ready-made 2D strips and caches up to five painted player outfits. One decoded player outfit uses about 6 MiB before graphics driver overhead. The added shadow draw projects each visible pose around its foot contact onto the same clipped receiver as contact shadows. A short-lived scorch with drifting haze and fading embers is stored for at most sixteen recent blast centers. Foot sampling now belongs to the individual walker. The existing dusty-ground test determines where puffs are allowed.

Run the asset and logic checks for transparent borders, pose registration, costume colors, detonation, paused aging and cleanup. The motion preview composites the actual strips on three baked surfaces outside Android. Device rendering, frame pacing, look of the KO transition and memory use still need physical review.
