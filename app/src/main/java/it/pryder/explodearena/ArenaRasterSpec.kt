package it.pryder.explodearena

import java.security.MessageDigest

/** Contract for an authored, opaque, map-wide static background. */
internal class ArenaRasterSpec(val logicalWidth: Int, val logicalHeight: Int, private val levelSha256: String) {
    fun accepts(authoredFor: String, pixelWidth: Int, pixelHeight: Int): Boolean {
        if (authoredFor != levelSha256 || !shaPattern.matches(levelSha256)) return false
        if (logicalWidth <= 0 || logicalHeight <= 0 || pixelWidth <= 0 || pixelHeight <= 0) return false
        if (pixelWidth > MAX_EDGE || pixelHeight > MAX_EDGE) return false
        if (pixelWidth.toLong() * pixelHeight > MAX_ARGB_BYTES / 4) return false
        if (pixelWidth % logicalWidth != 0 || pixelHeight % logicalHeight != 0) return false
        val density = pixelWidth / logicalWidth
        return (density in 2..4 || density == 6 || density == 8) && pixelHeight / logicalHeight == density
    }

    /** Cap the base decode before allocating memory. One sample step turns
     * 8x into 4x or 6x into 3x with the same world anchors. */
    fun sampleSize(width: Int, height: Int, freeHeap: Long): Int {
        val bytes = width.toLong() * height * 4
        return if (width >= logicalWidth * 6 && bytes > freeHeap / 4) 2 else 1
    }

    companion object {
        const val MAX_EDGE = 4096
        const val MAX_ARGB_BYTES = 32L * 1024 * 1024
        private val shaPattern = Regex("[0-9a-f]{64}")
        private val levelPattern = Regex("lvl[0-9]{3}\\.json")
        fun isLevelFilename(name: String): Boolean = levelPattern.matches(name)
        fun fingerprint(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
