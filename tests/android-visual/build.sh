#!/usr/bin/env bash
# Produce an isolated, temporary visual-fixture APK. Never build or sign a release here.
set -euo pipefail
cd "$(dirname "$0")/../.."
SDK=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
: "${SDK:?Set ANDROID_SDK_ROOT to an SDK with platform and build-tools 34}"
out=${1:?Pass a new output APK path}
test ! -e "$out" || { echo "Output already exists: $out" >&2; exit 2; }
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
BT="$SDK/build-tools/34.0.0"; AND="$SDK/platforms/android-34/android.jar"
mkdir -p "$T/src" "$T/dex"
cp app/src/main/java/it/pryder/explodearena/*.kt "$T/src/"
# Only the scratch fixture owns simulation stepping and loot randomness; no
# production source, package, state or signing identity is edited.
sed -i 's/if (game?.paused != true) { t += dt; screenT += dt }/if (screen != Screen.PLAY \&\& game?.paused != true) { t += dt; screenT += dt }/; s/repeat(steps) {/repeat(0) {/; s/aiSessionRandom = aiSessionRandom)/aiSessionRandom = aiSessionRandom, bonusRandom = VisualFixtureLoot.selected)/' "$T/src/GameView.kt"
# Render exactly the requested state. Do not spin on expensive identical HD
# frames while the Android instrumentation owns simulation time.
sed -i '/^            val canvas = holder.lockCanvas()/i\            if (VisualFixtureLoot.manualFrames \&\& VisualFixtureLoot.frameRequest == null) { Thread.sleep(10); continue }\n            val requested = VisualFixtureLoot.frameRequest' "$T/src/GameView.kt"
sed -i '/^            } finally { holder.unlockCanvasAndPost(canvas) }/a\            if (requested != null) { VisualFixtureLoot.frameRequest = null; requested.countDown() }' "$T/src/GameView.kt"
grep -q 'requested.countDown()' "$T/src/GameView.kt"
grep -q 'val requested = VisualFixtureLoot.frameRequest' "$T/src/GameView.kt"
# Stock comparison in this fixture only: suppress all SHA-bound art for the comparisons
# without changing the input JSON or introducing a production flag.
sed -i 's/ArenaRasterSpec.fingerprint(bytes)).apply/if (VisualFixtureLoot.useStockStageArt) null else ArenaRasterSpec.fingerprint(bytes)).apply/' "$T/src/Level.kt"
# Stage 2 terrain baseline keeps the verified map art and lighting.
sed -i 's/!previewRedesign \&\& mode == Mode.ADVENTURE \&\& level.index == 1 \&\&/!VisualFixtureLoot.useStockStageTwoOverlay \&\& !previewRedesign \&\& mode == Mode.ADVENTURE \&\& level.index == 1 \&\&/' "$T/src/Assets.kt"
# QA can disable only the new metal receiver at an otherwise identical tick.
sed -i 's/get() = steelWorks \&\& lights.isNotEmpty()/get() = !VisualFixtureLoot.disableSteelResponse \&\& steelWorks \&\& lights.isNotEmpty()/' "$T/src/ArenaLighting.kt"
sed -i 's/get() = directionalActors \&\& lights.isNotEmpty()/get() = !VisualFixtureLoot.disableActorResponse \&\& directionalActors \&\& lights.isNotEmpty()/' "$T/src/ArenaLighting.kt"
grep -q 'VisualFixtureLoot.disableActorResponse' "$T/src/ArenaLighting.kt"
grep -q 'VisualFixtureLoot.disableSteelResponse' "$T/src/ArenaLighting.kt"
grep -q 'VisualFixtureLoot.useStockStageTwoOverlay' "$T/src/Assets.kt"
sed -i 's/footDustArt?.let { art ->/footDustArt?.takeUnless { VisualFixtureLoot.disableFootDust }?.let { art ->/' "$T/src/Game.kt"
grep -q 'VisualFixtureLoot.disableFootDust' "$T/src/Game.kt"
grep -q 'VisualFixtureLoot.useStockStageArt' "$T/src/Level.kt"
grep -q 'bonusRandom = VisualFixtureLoot.selected' "$T/src/GameView.kt"
grep -q 'repeat(0)' "$T/src/GameView.kt"
kotlinc "$T/src/"*.kt tests/logic/ArcadeRouteDriver.kt tests/logic/Stage01CombatDriver.kt tests/logic/Stage01RewardDriver.kt tests/android-visual/Stage01VisualRun.kt \
    -classpath "$AND" -jvm-target 17 -include-runtime -d "$T/code.jar"
"$BT/d8" --release --min-api 24 --lib "$AND" --output "$T/dex" "$T/code.jar"
sed 's/<manifest /<manifest package="it.pryder.explodearena.visualfixture" /; s/<application/<application android:debuggable="true"/; s/android:name=".MainActivity"/android:name="it.pryder.explodearena.MainActivity"/; s@</manifest>@<instrumentation android:name="it.pryder.explodearena.Stage01VisualRun" android:targetPackage="it.pryder.explodearena.visualfixture"/></manifest>@' app/src/main/AndroidManifest.xml > "$T/manifest.xml"
"$BT/aapt2" compile --dir app/src/main/res -o "$T/res.zip"
"$BT/aapt2" link --manifest "$T/manifest.xml" -I "$AND" --min-sdk-version 24 --target-sdk-version 34 -A app/src/main/assets -0 wav -0 ogg -0 m4a -o "$T/unsigned.apk" "$T/res.zip"
(cd "$T/dex"; zip -q "$T/unsigned.apk" classes*.dex)
"$BT/zipalign" -f 4 "$T/unsigned.apk" "$T/aligned.apk"
keytool -genkeypair -keystore "$T/proof.jks" -storepass android -keypass android -alias fixture -dname CN=Local-Visual-Fixture -keyalg RSA -validity 2 >/dev/null
"$BT/apksigner" sign --ks "$T/proof.jks" --ks-pass pass:android --out "$T/visual.apk" "$T/aligned.apk"
cp "$T/visual.apk" "$out"
