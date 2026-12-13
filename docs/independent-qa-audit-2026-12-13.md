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
