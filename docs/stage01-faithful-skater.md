# Stage 1 Skater: original-template gameplay art

Newly painted character sheet based on the original Skater silhouette, red helmet,
petrol-teal jacket, muted tan areas, and dark crouched skate stance, in all four
original overhead views. The sixteen painted guides are artist inputs, not
shipped assets. Pack the exact two original resources with:

`python3 tools/pack_skater_painted_pose.py authored-skater.png`

- `anim/skater_idx.png`: 32 standing / idle poses.
- `anim/original_18_idx.png`: 32 original movement poses.
- Both use a 16×24 frame with (8,12) anchor, packed 8× RGBA with exact logical
  silhouettes and constrained per-frame color. Same original clip tables,
  frame durations, footsteps / contact projection, camera and movement.
- `anim/death_idx.png` is shared by the worker and Skater in the original. Reuse
  the already-authored matching knockout atlas with each character's own original
  selection and frame timing, not the worker's playback. No duplicated art.
- Bound to Adventure stage 0 with original map hash and original palette slot 0.
  Stand/move/KO load together or revert to stock. Other palettes, heroes, stages
  and modes keep the same prior behavior. The first HUD portrait frame matches
  the now-rendered Skater in this palette; original menu portrait is unchanged.

QA: `python3 tests/assets/check.py`, `bash tests/logic/run.sh`,
`bash tests/menu/run.sh`, and matched native Android SurfaceView stills of
idle / movement. No physical device compatibility or release claim.
