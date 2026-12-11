# Stage 1 visuals on Native Android

This opt-in fixture follows the host campaign route using the actual
Android GameView and stock first map. It exercises original spawn,
direction requests, real planted bombs and blast clearing, both keys,
both gates, and the final stage verdict. An observer captures the start,
a collectible key before pickup, the first open interior gate and the
result at equivalent native draw checkpoints.

For deterministic route evidence, the fixture removes enemies and
disables random drops. It does not teleport the player, grant keys, open
gates directly, redraw snapshots, or change the production application.
This is a progression and rendering check, not a combat or physical-phone
compatibility test. Native rendering runs on the actual SurfaceView;
only automatic advance is replaced by the route's fixed game ticks in
the scratch build.

On a private Android emulator (API 24+, portrait), with JDK 17,
Kotlin 1.9.x and Android SDK platform/build-tools 34:

```bash
export ANDROID_SDK_ROOT=/path/to/android/sdk
export ANDROID_SERIAL=emulator-5558
export JAVA_OPTS="-Xmx1100m"
out=$(mktemp -d)
bash tests/android-visual/build.sh "$out/stage01-fixture.apk"
fixture=it.pryder.explodearena.visualfixture
adb uninstall "$fixture" || true
adb install "$out/stage01-fixture.apk"
adb shell am instrument -w "$fixture/it.pryder.explodearena.Stage01VisualRun" | tee "$out/result.txt"
grep STAGE01_VISUAL_ROUTE_PASS "$out/result.txt"
for frame in Start Key Gate Finish; do
  adb exec-out run-as "$fixture" cat "files/$frame.png" > "$out/$frame.png"
done
adb uninstall "$fixture"
```

The temporary signing key and package are fixture-only. Never distribute
this APK as the game or use it to update a player's Android installation.
For the host route and checkpoint contract, run `bash tests/logic/run.sh`.

## Stage 1 encounter with the original enemy roster

Select the live combat route with:

```sh
adb shell am instrument -w -e scene combat \
  it.pryder.explodearena.visualfixture/it.pryder.explodearena.Stage01VisualRun
```

This keeps all four original crawlers active and seeds their normal patrol
stream. From the original spawn, the controller walks to an encounter, plants
a bomb and retreats. It waits for the natural fuse, a crawler hit and the
defeat effect to finish. A second planted bomb tests the player's KO and
actual respawn back at the spawn tile. No actors, damage, timers or visual
effects are injected. Random pickup drops are isolated. This is a scripted
visual test for one encounter, not a full Stage 1 combat playthrough.

Copy the actual SurfaceView captures with
`adb exec-out run-as it.pryder.explodearena.visualfixture cat files/Fuse.png`
(and likewise for Blast, Defeat, After, KO and Respawn).

## Stage 1 rare rewards and remote bomb

```sh
adb shell am instrument -w -e scene rewards \
  it.pryder.explodearena.visualfixture/it.pryder.explodearena.Stage01VisualRun
```

This deterministic visual route leaves the real map, blast handling,
drop creation, collection and player input path in use. It isolates
the four crawlers and controls only the loot RNG so the six rare drops
are reproducible. The fighter loses and regains a life, collects the
kick and remote pickups, plants and kicks a real remote bomb, and taps
the actual Android DETONATE target. Capture names: LettersBefore,
LettersAfter, Icons, Remote, Kicked and RemoteBlast.
