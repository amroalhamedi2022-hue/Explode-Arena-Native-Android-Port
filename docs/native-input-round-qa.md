# Android input hand-off and goal-driven round regression

Visual assets, layouts, simulation and audio cues are unchanged. A loss of
Android window focus cancels pending player commands and releases the analog
stick. Resize, screen changes and finished results also invalidate gestures.
A stale secondary-pointer event after focus returns cannot initiate a command;
the player must start a new touch. Secondary fingers can still operate live
controls while the stick is held, but cannot press a menu or a pause/result
option left over from another gesture.

The packaged-arena JVM checks add 23 Deathmatch, 23 Last Man Standing and 17
Domination outcomes without relying on a match timer. They intentionally stage
encounters but use the real player bomb, remote, damage, scoring, victory,
station pulse, and next-round logic. They are not complete free-play sessions
or hardware audio/visual checks.
