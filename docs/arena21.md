# Arena 21 — frame pacing and input

Source checkpoint based on Arena 20. No Android package produced.

- Display pulses replace an independent render timer. Hardware Canvas is attempted on API 26+ with software fallback on acquisition failure. The game worker drains a bounded touch queue before acquiring a surface buffer. Consecutive moves coalesce while pointer transitions retain their order.
- The 32 Hz simulation advances independently of display cadence. Quick stick taps from rest survive release before the next tick. A diagonal against a wall can follow the open component. Kicks and doors retain their priority.
- Player gait tracks distance and keeps its phase on turns. Temporary speed overrides restore the collected cruising speed. Enemy speed tables and original clip waits are unchanged.
- Camera bounds limit brick, structure contact and actor work. Intermediate display frames reuse the simulation step's light fields. Footprint extraction uses bulk pixel reads.
- The sixteen pickup records select individual badges including LIFE letters. Remote placement keeps the timed orb silhouette. Seven connected strips now use 28 frames each over the existing flame lifetime. The early light reaches farther and fades with flame age.

![Atlas samples, without in-game lighting](Arena-Effects.png)

## Checks and release gate

Host tests cover 18 campaign stages and the battle mode fixtures. Four seconds of uninterrupted walker travel at simulated 30, 60, 90 and 120 Hz gives 256 logical pixels at base speed and 320 boosted. Types 4 through 11 cover 89.5, 89.5, 140.5, 153.5, 166, 128, 64 and 64 logical pixels respectively. These checks exclude pathfinding waits. A hardware run is still required to judge perceived speed and frame delivery.

On the next authorized device run, compare the same camera route, dense chain reactions, diagonal stick turns and team fights on Pad 5 at 60 and 120 Hz. Check for missing blends, clipping and stale controls after pause. Capture ArenaFrame logs during active play. Each five-second window reports submitted frames per second, p95 post interval, p95 loop duration including buffer waits, intervals over 33.33 ms, and p95 event age when consumed (-1 for no events). Millisecond bins saturate at 250. Use a system trace to confirm actual presentation and touch-to-display latency before claiming smooth gameplay.
