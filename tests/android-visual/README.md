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

## One continuous Stage 1 run with enemies, stock comparison and result

Use the same fixture APK for both runs:

```sh
for art in stock candidate; do
  adb shell am instrument -w -e scene combined -e routeDelay 94 -e art "$art" \
    it.pryder.explodearena.visualfixture/it.pryder.explodearena.Stage01VisualRun
done
```

The combined route starts with the four original crawlers active, waits for
the planted fuse and a crawler defeat, verifies a real knockout and respawn,
then continues in that same world through the two keys and gates to the
results screen. If another crawler takes a life, the route planner retries
only after a natural return to spawn; picked keys and broken bricks persist.
No lives, keys, invulnerability, timers, enemies or level cells are injected
or altered by the fixture. The random drop stream is disabled for both runs.
The encounter and fixed post-respawn wait make this route reproducible, not
a claim about all possible Stage 1 playthroughs.

Stock art in this diagnostic means the port's own stock sprites, tiles and
HUD path. The scratch fixture disables SHA-bound Stage 1 art for that mode
without changing level data. It is not a capture of the S60 executable.
Look for the same `STAGE01_COMBINED_PASS` checkpoint state hashes in the two
reports. Android SurfaceView files: Start, Fuse, Blast, Defeat, After, KO,
Respawn, Key, Gate and Finish. The reported tile and blast counts refer to
the last successful route attempt, not all attempted movement or combat.

## Stage 2 registered scenery and breakables

Use the same fixture APK for both art modes, as above, with
`-e scene stage02 -e art stock|candidate`. Save each run's files before
starting the next one: Spawn, Encounter (a planted normal bomb), Blast,
RouteStart, Key, Gate and Finish. The first three captures keep all eight
original enemies active. A separate deterministic route resets the round
and removes enemies, but walks the original route, breaks blocks using
normal planted fuses, and collects all three original keys and opens all
three doors, including the exit. This separates art alignment and
progression from AI survival. A matching state signature at the seven
checkpoints is evidence that the art switch has not changed that route;
it is not an end-to-end combat or frame-rate test. Stage 1's accepted flame
art is not modified by this batch.

## Stage 5 slate halls

Run the same private fixture with `-e scene stage05 -e art stock|candidate`.
Use one APK. The opening asserts all eleven original enemies (3 crawlers, 2
green aliens, 6 beetles); the physical bomb and MENU hit regions are sent
Android touch events. The independent route isolates the enemy simulation
while preserving the original terrain, timed blasts, three keys, three
gates and victory. Captures include Spawn, Encounter, Blast, RouteStart,
Center, Key, Gate and Finish. Compare both `STAGE05_PASS` signatures.

Object identities: map `lvl004`, 384×320 logical pixels; painted opaque
4× backdrop, 7.5 MiB decoded at ARGB_8888. The dynamic layer is layer 3:
all 100 breakables use the exact stock 219/220/229/230 sunstone signature
and its existing 8× painting. Type 11 variant 1 uses the same stock beetle
atlas as type 10 when both resolve to the identical fallback, with original
16×18 frame geometry, pivot (8,9) and its own motion schedule. Type 9
variant 3 likewise shares the stock alien atlas with type 7. No map data,
fire assets, controls, event timing or collision changes.

## Stage 6 terracotta maze

Run the same scratch fixture with `-e scene stage06 -e art stock|candidate`
and compare the `STAGE06_PASS` signatures. With all seven enemies active,
it plants a bomb via the Android touch target, waits for its normal fuse,
and checks pause via the MENU hit region. The independent isolated route
walks the maze, collects the original key, opens the only gate (the exit)
and checks the win. Save Spawn, Encounter, Blast, RouteStart, Center, Key
and Finish before launching the next variant.

The 4× backdrop binds to stock `lvl005` only. The 34 breakables remain
dynamic using original layer 3 tile IDs 103/104/113/114 and a fresh 8×
transparent shard at the original visual anchor. Gameplay, map JSON and
approved original-style explosion frames are unchanged.

## Stage 7 orchard walls

Select `-e scene stage07 -e art stock|candidate`. The opening verifies the
original pair of worms, the Android bomb touch and its unmodified fuse,
and MENU. The separate deterministic enemy-isolated key/door route
checks both keys, both gates and victory. Save Spawn, Encounter, Blast,
RouteStart, Center, Key, Gate and Finish before rerunning a variant.
The 4× orchard plate is bound to `lvl006`. All 14 dynamic fieldstones
and both worms share art with their *exact* stock Stage 4 identity.

Linux x86-64 verification without a preconfigured Android emulator, from
the repository root, with SDK 34/platform-tools and Kotlin 1.9.x:

```bash
out=$(mktemp -d)
bash tests/android-visual/run-emulator.sh "$out" stage07 STAGE07_PASS \
  Spawn Encounter Blast Center Key Gate Finish &
qa=$!
bash tests/android-visual/build.sh "$out/proof.apk" && touch "$out/request"
wait "$qa"
test -f "$out/matched"
```

This runner downloads checksum-pinned packages from Google, uses its own
device and ADB server, and requires about 4 GiB of free space. Use it only
on an isolated machine without another emulator on port 5558. It runs
stock and candidate from the same scratch APK and verifies the checkpoint
signatures and PNG headers. If a test fails, inspect the numbered logs;
use a rebuilt scratch APK and a fresh `request`, or `touch "$out/halt"`
while idle to stop. The runner does not sign or produce a public release.

## Stage 8 grass keep

Select `-e scene stage08 -e art stock|candidate`. The opening retains the
original three worms and one green alien, and sends Android bomb and MENU
touches. The separate enemy-isolated route goes to the real exit and
leaves the original unused key-3 door locked. There are three physical
keys but only two distinct IDs; the fixture verifies that each opened
door matches an actual collected key, not that the player opens every
door. Compare the captured gameplay signatures between both art modes.

The opaque 4× keep plate binds only to original `lvl007`. The 37 original
fieldstones remain dynamic in layer 4, and variant-3 type-6 art is reused
only with the same original alien sheet and frame geometry. No motion
schedule, terrain collision or fire art is modified.

## Stage 9 Pillar Court

Select `-e scene stage09 -e art stock|candidate`. The opening asserts all
six original enemies (four worms, two green aliens), fires one natural
fuse and verifies bomb and MENU touches. The independent movement
fixture takes both original keys to the exit, leaving the original
unmatched key-3 gate locked. Compare both gameplay signatures.

The 4× plate is only loaded for the exact `lvl008` map. Dynamic layer 1
uses the original 23 fieldstone and six slate shard signatures; two
previously authored materials are shared without overriding any motion,
gameplay timing, map collision, or explosion art.

## Stage 10 Upper Exit

Select `-e scene stage10 -e art stock|candidate` (marker
`STAGE10_PASS`). At the real spawn the fixture checks all thirteen
original enemies, actual Android bomb and menu touches, and an unmodified
fuse. The independent enemy-isolated route checks all three keys,
all three gates, and the exit along the full height of the map. The
4× isolated `lvl009` plate contains both pillar rooms and the original
charcoal ground and upper-left silver frame; the 150 exact layer-2
fieldstones remain dynamic. Preserve the same stock and candidate
capture names as Stage 8; Gate records the approach to the upper exit.

### Stage 11: steel court and woodland clearing

Run with `-e scene stage11 -e art stock|candidate` (marker `STAGE11_PASS`).
Compare Spawn, Encounter and Blast with the four original enemies and
the normal fuse. The independent route isolates enemies and follows both
key IDs to the upper exit. Center captures the upper steel court. At least
one of the two key-1 internal gates must open before the key-3 exit.

The stage's unchanged `lvl010.json` binds a separately painted 4× plate.
The upper steel wall silhouette and the lower clearing retain the original
layout. Layer 4 binds the new 8× blue steel diamond for 13 cells and the
shared fieldstone for eight. Verified source atlas families supply the
crawler, worm and beetle. The five original kind-65 markers have no
production Adventure renderer in this port and gain no invented art.

### Stage 12: blue steel works

Select `-e scene stage12 -e art stock|candidate` (marker `STAGE12_PASS`).
On the tablet fixture the five original enemies are active for Spawn,
Encounter and Blast. The independent route exercises both keys and both
gates before real victory. Capture Steel and SteelBase at the same route
tick; both use the same background, shadows and diffuse light. SteelBase
disables only the new directional glint in the scratch fixture. No new
sprite geometry or lighting option affects gameplay or the approved fire.

The independently painted 4× plate is fingerprint-bound to `lvl011.json`.
Stage 12 reuses the 8× diamond for the 42 exact source-signed steel cells
and retains the original crawler and green-alien actor identities.

### Stage 13: pipe galleries, mixed breakables

Select `-e scene stage13 -e art stock|candidate` (marker `STAGE13_PASS`).
The route isolates combat after the original seven-enemy encounter. The
central pipe room, the gates and Steel/SteelBase are captured on the normal
Android SurfaceView. Verify four physical pickups and four gate slots
without requiring the route to pick up a duplicate key. The only runtime
material toggle in SteelBase is the extra steel receiver; the new backdrop,
ambient lighting and shadows remain intact.

The unchanged `lvl012.json` binds a new 4× RGB plate. Its live breakable
layer resolves 43 exact steel diamonds and 33 separate matte teal clusters.
The fixture verifies that the renderer classifies every occupied breakable
from its exact stock identity, and the latter family never uses the
directional steel reflection.

### Stage 14: blue manifold and animated receivers

Select `-e scene stage14 -e art stock|candidate` (marker `STAGE14_PASS`).
The original 12-enemy opening is exercised separately. A controlled
renderer encounter places the Worker and one existing crawler on legal
cells beside a real detonating bomb, advances genuine animation poses,
and captures ActorLight/ActorBase at the same simulation tick. ActorBase
suppresses only the new directional actor shading and cast-shadow shift,
leaving the old contact core, diffuse scene light and all art in place.
The route resets the level, isolates enemies and reaches the original exit
through all three keys and gates. Steel/SteelBase still isolates only steel.

The freshly painted 4× manifold plate is tied to `lvl013.json` and the 40
live steel cells reuse the verified exact original diamond identity.
Identity, palettes, animation and AI logic are unchanged.

### Meadow art benchmark: weathered fieldstone and ground-contact dust

On the owner fork use `stage04 STAGE04_PASS Spawn Encounter Blast Center DustBase StoneBefore StoneAfter Key Gate Finish` with the normal two-pass runner. The original six-enemy opening and unmodified input/route remain separate from the controlled visual checks. On the original courtyard ground, a four-tick real walk emits one puff on the weathered floor, explicitly none on the adjacent grass. Idle exhausts the puff lifetime; the stock pass never emits. Center and DustBase are the same Android SurfaceView state with only the new dust layer toggled. The overlay contributes at most eight short-lived instances and never enters gameplay state.

StoneBefore/After follows one original 558/559/574/575 cell in a controlled legal position: original geometry, a real simulation blast, then after flame decay. The sandstone medallion family and other maps that reuse the older fieldstone are unchanged. This is one materials/effects slice, not approval of the character, fire or overall benchmark, and not a physical-device or release claim.

### Courtyard composition correction

`stage04 STAGE04_PASS Center StoneBefore StoneAfter BlueBefore BlueAfter`
also checks 22 foreground grass contacts on eligible original fieldstone
cells (grass base, no fixed overlay). The tuft stays within the stone's
original cell and disappears with its matching live obstacle; shadow contact
also stops. Blue/gold blocks remain 32 exact native cell identities; the
new continuous material art is not applied to the shared later-stage sprite.

`python3 tests/visual-unit/verify_meadow_alignment.py` requires Pillow,
NumPy and SciPy. It composites stock fixed layers as the runtime does
without destructibles and compares 16 original layer-7 courtyard landmarks.
The localized correction restores the authored colors to the original
landmarks; no level JSON, collider, camera or area outside the courtyard
region was moved. This does not certify every exterior tree placement.

### Shared Adventure effects and touch feedback

Run the stage04 fixture with frames Center, Blast, StoneBefore, StonePeak,
StoneDecay, StoneAfter, BlueBefore and BlueAfter. The two intermediate frames
use ticks 4 and 14 of the same 48-tick wait after the controlled blast.
They expose the active flame and fading smoke without modifying the route.
For stages 2 through 14 the test inspects the seven strips actually held by
the running game, checking all 14 frames per strip at 8x, break dust at 6x
and reappearance at 4x. The original and terrain-only controls must retain
their 1x assets. The normal fixture also exercises the action and menu hit
targets. It does not measure physical touch latency.
