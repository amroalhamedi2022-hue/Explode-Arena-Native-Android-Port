package it.pryder.explodearena

/** A draw-space contact estimate; never consumed by movement, collision or timing. */
internal data class SpriteFootprint(val x: Float, val y: Float, val radius: Float) {
    companion object {
        fun fromAlpha(w: Int, h: Int, solid: (Int, Int) -> Boolean): SpriteFootprint? {
            // A lone low pixel is not a supporting surface. The lower two rows
            // of the last supported silhouette also keep thin side-on boots valid.
            for (bottom in h - 1 downTo h / 2) {
                val upper = bottom - 1
                var left = w
                var right = -1
                var count = 0
                var lower = 0
                var supported = false
                for (x in 0 until w) {
                    val touches = solid(x, bottom)
                    if (touches) {
                        lower++
                        supported = supported || (maxOf(0,x-1)..minOf(w-1,x+1)).any { solid(it,upper) }
                    }
                    if (touches || solid(x, upper)) {
                        left = minOf(left, x)
                        right = maxOf(right, x)
                        count++
                    }
                }
                if (lower == 0 || count < 2 || (lower == 1 && !supported)) continue
                return SpriteFootprint((left + right + 1) * .5f, bottom + .72f,
                    ((right - left + 1) * .52f).coerceIn(2.65f, 6.45f))
            }
            return null
        }
    }
}
