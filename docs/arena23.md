# Arena 23 — movement decisions and reward feedback

A match owns its search arrays. Movement decisions still read the current grid, doors, bomb cells and active flames. Refreshing those layers directly avoids looking up every object for every cell. The single-target heuristic is evaluated on demand. Multiple goals use an exact two-pass Manhattan distance transform. Search order, tie breaking, wall and brick behavior, simulation rate and fuse timing stay unchanged.

The main control deck now shows collected kick, remote, speed and temporary effects between the touch targets. Permanent speed remains visible during a temporary override. The ring uses the actual time remaining on the effect and changes color in its last quarter. No new touch targets are introduced.

## Verification

The host tests exercise real campaign progression and local CPU modes. The gameplay suite includes the six effect lifetimes and checks the new distances against the minimum for every cell. An independent JVM comparison against 1cbe2e4 returned identical first steps for 240 seeded boards with 1, 2, 8 or 64 goals. Repeating the inputs ten times on a 25 by 21 board yielded the following two samples after warm-up.

| Search | Time for 2,400 decisions | JVM thread allocation in second sample |
| --- | --- | --- |
| Prior | 205 and 143 ms | 25,373,760 bytes |
| Reused workspace | 44 and 35 ms | 320 bytes |

These figures cover firstStep with prepared input arrays and a preallocated workspace. They exclude game updates, input, rendering, device performance and thermal behavior. Compare the same stage and camera route on a physical tablet before drawing conclusions about FPS. Local multiplayer menus still represent CPU opponents.
