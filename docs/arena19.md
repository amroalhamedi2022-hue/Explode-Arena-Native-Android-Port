# Arena 19

Keep the Adventure and Battle HUD selection separate. Map art, costumes, lighting
and flame strips are shared. No changes to map JSON, bomb reach, collision,
AI, scores, round rules, audio or save format.

* Rebuild the registered 6x static scenery with bash tools/render_battle.sh
  (Pillow and JDK 17+). Uses the level's non-brick layers and the four
  materials in tools/art/surfaces.png. A changed JSON hash requires reviewing
  registration before updating ArenaBrickArt. Six additional reliefs for maps 25, 26, 30, 33,
  37, 38 and 40 are selected by all four tile IDs. Unmatched composites
  keep their stock drawing path.
* Compile tools/RunnerArt.java and tools/FirePlumes.java with javac.
  RunnerArt takes the path to anim/hd/arcade15/enemy_8-variant3.png.
  FirePlumes takes the directory anim/hd/arcade01/plumes. Preserve the older
  complete flame family for fallback.
* The simulation stays at 32 ticks per second. Interpolate from the previous
  tick only in presentation. Snap discontinuities at half a cell.
* Run tests/assets/check.py for registration, silhouette and seam checks,
  tests/logic/run.sh for rules and movement, tests/menu/run.sh for UI logic.
  A passing logic suite does not certify LAN sessions, touch input or frame rate.
