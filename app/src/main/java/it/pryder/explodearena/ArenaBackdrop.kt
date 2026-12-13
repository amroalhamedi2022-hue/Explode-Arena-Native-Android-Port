package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.IOException
import java.util.Locale

/** Fixed scenery only; destructible bricks and map objects stay in Game's dynamic passes. */
internal class ArenaBackdrop private constructor(
    private val raster: Bitmap,
    internal val authored: Boolean,
    width: Int,
    height: Int,
) {
    private val world = Rect(0, 0, width, height)
    private val hdPaint = Paint().apply { isFilterBitmap = true }

    fun draw(canvas: Canvas, paint: Paint) {
        if (authored) canvas.drawBitmap(raster, null, world, hdPaint)
        else canvas.drawBitmap(raster, 0f, 0f, paint)
    }

    companion object {
        fun load(assets: AssetManager, level: Level, stock: TileSet): ArenaBackdrop {
            val candidate = authored(assets, level)
            return ArenaBackdrop(candidate ?: level.prerender(stock), candidate != null, level.width, level.height)
        }

        private fun authored(assets: AssetManager, level: Level): Bitmap? {
            val sha = level.sourceSha256 ?: return null
            val spec = ArenaRasterSpec(level.width, level.height, sha)
            val battle = ArenaBrickArt.isBattle(level)
            val folder = if (battle) "battle" else "hd"
            val base = String.format(Locale.ROOT, "levels/$folder/lvl%03d", level.index)
            val path = if (battle) "$base.jpg" else "$base.png"
            val mime = if (battle) "image/jpeg" else "image/png"
            return try {
                // Exactly one SHA-256 and optional LF; never decode art that belongs to a different map revision.
                val bound = assets.open("$base.sha256").use { stream ->
                    val bytes = ByteArray(66)
                    var count = 0
                    while (count < bytes.size) {
                        val read = stream.read(bytes, count, bytes.size - count)
                        if (read <= 0) break
                        count += read
                    }
                    bytes.decodeToString(0, count).removeSuffix("\n")
                }
                if (sha != bound) return null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
                assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
                if (!spec.accepts(bound, bounds.outWidth, bounds.outHeight) || bounds.outMimeType != mime) return null
                val runtime = Runtime.getRuntime()
                val available = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
                val sample = spec.sampleSize(bounds.outWidth, bounds.outHeight, available)
                val registerGate = level.index == 3 && sha == ArenaBrickArt.STAGE04_SHA &&
                    bounds.outWidth == 1568 && bounds.outHeight == 1280 && sample == 1
                assets.open(path).use { source ->
                    BitmapFactory.decodeStream(source, null, BitmapFactory.Options().apply {
                        inScaled = false
                        inSampleSize = sample
                        inMutable = registerGate
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    })
                }?.let { bitmap ->
                    if (!bitmap.hasAlpha() && spec.accepts(bound, bitmap.width, bitmap.height)) {
                        if (registerGate) with(MeadowGateRegistration) {
                            val patch = IntArray(WIDTH * HEIGHT)
                            bitmap.getPixels(patch, 0, WIDTH, LEFT, TOP, WIDTH, HEIGHT)
                            align(patch)
                            bitmap.setPixels(patch, 0, WIDTH, LEFT, TOP, WIDTH, HEIGHT)
                        }
                        // Only full, opaque images can safely share mip levels.
                        // Never mix neighboring animation frames or tile edges.
                        if (bitmap.width >= level.width * 6) bitmap.setHasMipMap(true)
                        bitmap
                    }
                    else { bitmap.recycle(); null }
                }
            } catch (_: IOException) { null }
        }
    }
}
