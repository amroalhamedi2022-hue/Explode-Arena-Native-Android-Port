package it.pryder.explodearena

/** Register the static courtyard wall against gate (9,11) in the 4x meadow raster.
 * Coordinates below are texture pixels. Nothing here moves a sprite or a collision cell. */
internal object MeadowGateRegistration {
    const val LEFT = 368
    const val TOP = 640
    const val WIDTH = 416
    const val HEIGHT = 320

    private fun ramp(value: Int, lo: Int, hi: Int): Float {
        val t = ((value - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        if (t <= 0f) return a
        if (t >= 1f) return b
        fun channel(shift: Int): Int {
            val u = (a ushr shift) and 255
            val v = (b ushr shift) and 255
            return (u + (v - u) * t + .5f).toInt() shl shift
        }
        return -0x1000000 or channel(16) or channel(8) or channel(0)
    }

    fun align(patch: IntArray) {
        require(patch.size == WIDTH * HEIGHT)
        val source = patch.copyOf()
        fun pixel(x: Int, y: Int) = source[(y - TOP) * WIDTH + x - LEFT]
        // The wall ends at 587 and restarts at 652. Match the opening to [576,640).
        for (y in 676 until 848) {
            val vertical = ramp(y, 676, 716) * (1 - ramp(y, 784, 848))
            for (x in 399 until 747) {
                val weight = vertical * ramp(x, 452, 526) * (1 - ramp(x, 652, 704))
                val sx = x + (weight * 11.5f + .5f).toInt()
                // Keep the coping straight. Compress only the recessed band,
                // ending the cut at the two existing masonry joints.
                val inset = (y - 734).coerceIn(0, 20) * .6f
                val dy = inset * (1 - ramp(y, 780, 806)) *
                    ramp(x, 399, 408) * (1 - ramp(x, 741, 747))
                val sy = y + dy.toInt()
                var wall = mix(pixel(sx, sy), pixel(sx, sy + 1), dy - dy.toInt())
                // Carry the courtyard path between the jambs through the old baked sill.
                if (x in 576..639 && y in 716..775) {
                    wall = mix(wall, pixel(x + 12, y - 62), ramp(y, 716, 736))
                }
                // Leave a narrow contact shadow. The next row is playable grass,
                // including when all four destructible stones have disappeared.
                if (y >= 768 && x in 464..719) {
                    val grass = pixel(x, y + 96)
                    val fade = ramp(x, 464, 509) * (1 - ramp(x, 690, 719))
                    wall = mix(wall, grass, fade * ramp(y, 768, 776) * (1 - ramp(y, 798, 848)))
                }
                patch[(y - TOP) * WIDTH + x - LEFT] = wall
            }
        }
    }
}
