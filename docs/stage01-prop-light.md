# Stage 1 occluded light on foreground props

The golden fire/fuse field already lit the floor, masonry, live actors and
bombs. It now also supplies a restrained warm material response to the brass
key, visible pickups, gate and the painted knockout sprite. Neither emitters,
flame artwork, ground blending, previous receiver grades nor dynamic shadow
math are changed. No new art, texture allocation or simulation dependencies.

Gate faces sample the existing occluded field on their own side of the
threshold. For a horizontal gate those are north/south; for a vertical gate
they are west/east. Complementary clips preserve a single sprite's frame,
pivot, footprint and order, with a one-draw path when both grades match.
An unlit or disabled arena follows the previous ungraded path, and the
existing Level 0 checksum binding remains in effect. Closed/open gate
collision and rules are unchanged.

Run `bash tests/logic/run.sh` for closed- and open-gate material response
and zero-light cleanup. The Android comparison freezes the same live fuse
next to Stage 1's closed horizontal gate with identical props on the near
and far sides. Only the receiver paint is toggled for the matched images.
