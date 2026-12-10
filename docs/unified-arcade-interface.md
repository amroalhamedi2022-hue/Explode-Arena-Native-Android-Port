# Unified native Arcade presentation
The visual reference is the actual Symbian Arcade capture, not Deathmatch.
Adventure displayed an unboxed bottom-of-world LIFE/portrait row and lives
ticks at the left, capacity near logical x=40 and flame range near x=88.
The original main and mode menus have a purple lunar scene, amber selected
items, pink inactive items and cyan section headings.

Stage 1 restores that hierarchy. The compact in-world row replaces the
separate dashboard of boxed text. Keys and score are kept as supplementary
state from the port. Physical Symbian keys are not an on-screen precedent:
the thin violet/ink stick, bomb and detonate actions are explicitly Android
touch additions. They use the same authored material family, with amber
only when meaningful for selection/action. Main/Arcade navigation keeps
original logos, artwork, backgrounds, menu order and coordinates; a single
legible type treatment replaces hard-scaled small menu glyphs. The pause
panel uses the same treatment and an existing tested touch layout.

The stage scope, camera, world art, collision geometry, simulation clocks,
joystick capture/drag/ownership and bomb commands stay unchanged. Original
number of lives remains in the simulation; five prominent ticks and a
compact overflow count display the original status without losing a value.
No interface from this candidate should be extended to more stages before review.
