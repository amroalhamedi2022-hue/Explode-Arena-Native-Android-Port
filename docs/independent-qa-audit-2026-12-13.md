# Independent QA audit — 2026-12-13

Reviewer: ChatGPT GPT-6.2, independent of Astra/Work. Owner requested evidence-based credit-saving audit. Production inspection only; no new build, CI rerun, merge, source or art changes. This document is stored separately from the development branch.

## Pinned evidence
- Candidate: [555503eec47e8e38f4f6d10e90d71317fcbdf354](https://github.com/amroalhamedi2022-hue/Explode-Arena-Native-Android-Port/commit/555503eec47e8e38f4f6d10e90d71317fcbdf354) (work/meadow-contact-light).
- Baseline: [main 4b4d70f64d288fb342abc8dada06353d6ddca00d](https://github.com/amroalhamedi2022-hue/Explode-Arena-Native-Android-Port/commit/4b4d70f64d288fb342abc8dada06353d6ddca00d).
- [Existing successful regression run 49078753256](https://github.com/amroalhamedi2022-hue/Explode-Arena-Native-Android-Port/actions/runs/49078753256), job 150968722666, same candidate SHA. Independently reviewed 752 log lines and counted 261 PASS lines; no explicit error/assertion/failure lines in that log. These are historical automated results, not newly executed tests or 261 necessarily independent tests.

## Independent verification completed
- Both recursive Git trees untruncated. All 41 map JSON blobs identical to pinned main (18 Adventure, 23 battle maps); this is not direct comparison to S60 SIS or visual alignment certification.
- All 180 baseline assets unchanged; 149 added; total 329; zero zero-byte assets; no tracked baseline files removed.
- 18/18 Adventure HD backdrops and matching SHA-256 binding filenames; 70,086,315 bytes combined PNG size. No independent HD backdrops for battle levels 018–040; shared HD art may still be used.
- 15 sound samples and 18 music files (six tracks in three formats), unchanged.
- Production source: 26 added, 8 modified, 4 unchanged files.
- Existing CI confirms map layers/grids/spawns/binding hashes; dimensions and pivots; 69 animation strips; 98 flame frames; 32 large green runner poses; 160 contact poses; 46 gates including 7 side exits; 164 chain cases; 18-stage scripted campaign; 23 Deathmatch and LMS maps; 17 Domination and 13 CTF maps; logical timing at 30/60/90/120 Hz and uneven cadence; control layout at ten sizes. Host tests, not physical Android frame pacing or visual approval.
- Android visual fixture docs distinguish stock port art from S60 runtime; some routes isolate navigation by removing enemies. Do not call those full live-combat playthroughs.

## Additional release findings
- [Trial workflow](https://github.com/amroalhamedi2022-hue/Explode-Arena-Native-Android-Port/blob/555503eec47e8e38f4f6d10e90d71317fcbdf354/.github/workflows/native-trial.yml) generates fresh random PKCS12 signing identity on each run, deletes key and retains artifact for three days. This does not support stable in-place upgrades across trial builds. Before release, establish owner-authorized persistent signing, compare signer certificate SHA-256 with installed APK if compatible key exists, test update and save preservation. Never publish private keys. Do not build until ready.
- [Gradle config](https://github.com/amroalhamedi2022-hue/Explode-Arena-Native-Android-Port/blob/555503eec47e8e38f4f6d10e90d71317fcbdf354/app/build.gradle.kts): applicationId it.pryder.explodearena, versionCode 43, versionName 0.43, minSdk 24, target/compileSdk 34. Check version increment and application identity before upgrade.
- [Source manifest](https://github.com/amroalhamedi2022-hue/Explode-Arena-Native-Android-Port/blob/555503eec47e8e38f4f6d10e90d71317fcbdf354/app/src/main/AndroidManifest.xml) declares portrait activity, no INTERNET permission. CPU battle tests do not certify network/LAN. Inspect merged manifest and network implementation if required.

## Credit-saving handoff
Independent reviewer: pinned tree and blob equality, asset inventory, deterministic metadata validation when bytes accessible, resource references/fallback audit, CI log and coverage audit, version/signing/config review, artifact hash and signer comparison when accessible, targeted diff audit and coverage gaps. Do not repeat unchanged successful CI merely for confirmation. Revalidate affected tests when inputs change.
Astra/Work: faithful visual art judgment, natural textures, on-screen alignment and occlusion, antialiasing in motion, character and explosion quality, multiplayer visual coverage, live emulator/device playthrough, audio/touch/frame pacing/memory, final signed release.
Use PASS/FAIL/UNVERIFIED; distinguish historical log evidence from fresh tests. No visual certification from file presence or host tests. Unpushed Work-local changes and direct binary image inspection are unverified. No guarantee of zero error; report exact scope and evidence.


## Supplement — additional independent execution, 2026-12-13

### Owner scope clarification
Astra/Work remains the full project owner for all development, testing, integration and release work. GPT-6.2 is only a temporary supplemental reviewer during the owner's credit exhaustion, not a replacement or permanent division of ownership. This document records reproducible evidence so Astra can avoid needless repetition. No production changes or APK build authorized by this audit.

### Additional inventory and reference checks (fresh, independent)
At the same pinned candidate SHA 555503eec47e8e38f4f6d10e90d71317fcbdf354:
- 329 asset files, 319 distinct Git blob IDs, 105,324,436 bytes total.
- 7 identical-content groups, 10 extra file copies, 168,180 bytes of duplicate raw file storage. Groups include identical menu/game font metadata and atlases, menu003/menu011 JSON, alien_death/hero_respawn WAV. Equal content does not establish redundancy at runtime. No deletion or deduplication recommended for this tiny potential saving; do not assume APK size saving equals raw bytes.
- Scanned 11 source files (Assets, ArenaBrickArt, GameView, MainActivity, Level, TitleMenuArt, FaithfulStageHud, ArcadeHudArt, OriginalBitmapText, MenuScreen, ArenaBackdrop). All 25 distinct quoted literal paths beginning with anim/levels/menu/hud/bitmap_text/music/sounds and ending in png/json/wav/ogg/m4a/sha256 exist in the pinned tree. Dynamic/interpolated paths and runtime selection not included; not a comprehensive reference audit.
- Existing CI invokes tests/assets/check.py, tests/logic/run.sh, tests/menu/run.sh. It does not directly invoke tests/visual-unit/FootstepDustTest.kt, MeadowGateTest.kt, or verify_meadow_alignment.py. This is a coverage distinction, not evidence that Astra never ran those separately. CI is host-only and does not assemble the Android app.

### New local tests actually executed
Environment: kotlinc-jvm 1.9.0, JRE 21.0.12.1; existing CI uses Kotlin 1.9.24 / Java 17. No Android SDK or emulator involved. Temporary local copies reconstructed from exact connector source, verified with git hash-object against the pinned Git tree before running:
- app/src/main/java/it/pryder/explodearena/FootstepDust.kt: 78530044cb0a94a9bc08b45d5e23ac26edf838ca
- tests/visual-unit/FootstepDustTest.kt: e8c060a02b7df301d60a9538a33df9f2a3a95f87
- app/src/main/java/it/pryder/explodearena/MeadowGateRegistration.kt: c0e1ea854ad981d46a36516b981f1f09ae7abcb4

Commands (in isolated scratch directory, no production repository changes):
    kotlinc FootstepDust.kt FootstepDustTest.kt -include-runtime -d dust.jar
    java -jar dust.jar
Actual output:
    FootstepDust: 7 checks passed (stride, split, idle, terrain boundary, teleport, reverse, hard ground)

Independent synthetic gate test: compiled the exact MeadowGateRegistration.kt with the following temporary harness (not added to production).
    package it.pryder.explodearena
    import kotlin.random.Random
    fun main() = with(MeadowGateRegistration) {
        val count = WIDTH * HEIGHT
        val random = Random(12345)
        val original = IntArray(count) { random.nextInt() or 0xff000000.toInt() }
        val a = original.copyOf()
        val b = original.copyOf()
        align(a); align(b)
        check(a.contentEquals(b))
        var changed = 0
        for (i in a.indices) {
            val x = LEFT + i % WIDTH
            val y = TOP + i / WIDTH
            if (a[i] != original[i]) {
                check(x in 399..746 && y in 676..847)
                changed++
            }
            check(a[i] ushr 24 == 255)
        }
        check(changed > 0)
        for (color in intArrayOf(0xff000000.toInt(), 0xffffffff.toInt(), 0xff123456.toInt())) {
            val flat = IntArray(count) { color }
            align(flat)
            check(flat.all { it == color })
        }
        check(runCatching { align(IntArray(count - 1)) }.exceptionOrNull() is IllegalArgumentException)
        println("PASS synthetic gate patch: deterministic, bounded, opaque, flat-color invariant, rejects wrong length; $count pixels, $changed changed")
    }
Actual output:
    PASS synthetic gate patch: deterministic, bounded, opaque, flat-color invariant, rejects wrong length; 133120 pixels, 46844 changed

PASS for existing 7-check dust fixture and synthetic gate invariants on the stated local JVM. UNVERIFIED: true image alignment, exact jamb/grass colors on original raster, Android rendering, visual quality and physical movement. The real image-based MeadowGateTest and verify_meadow_alignment.py were inspected but not executed because binary image bytes were not available in scratch. Do not count synthetic pixels as map pixels or as independent tests. Preserve this distinction in handoff.

### Remaining priority
No need to re-run unchanged proven checks solely for confirmation. When Astra resumes, prioritize actual candidate renderer, visual gaps, full combat, real multiplayer requirements, final signing and upgrade, and revalidate tests affected by later changes. The whole project remains Astra's responsibility.
