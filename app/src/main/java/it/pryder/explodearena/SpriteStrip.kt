package it.pryder.explodearena

/** Logical sprite geometry is independent of the raster resolution. */
internal class SpriteStrip(val width: Int, val height: Int, val frames: Int) {
    init { require(width > 0 && height > 0 && frames > 0) }

    fun density(bitmapWidth: Int, bitmapHeight: Int): Int? {
        val logicalWidth = width.toLong() * frames
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || bitmapWidth.toLong() % logicalWidth != 0L) return null
        val multiple = bitmapWidth.toLong() / logicalWidth
        if (multiple !in 1L..8L || height.toLong() * multiple != bitmapHeight.toLong()) return null
        return multiple.toInt()
    }

    fun frame(index: Int): Int = Math.floorMod(index, frames)
}
