package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import org.json.JSONObject

/**
 * Font bitmap originali estratti da menu.nps / explode.nps (ASCII 32..126).
 * menu_0/game_0 = piccolo bianco (10 px), menu_1/game_1 = grande dorato (18 px).
 */
class OriginalBitmapText(assets: AssetManager, name: String, faithfulAtlas: String? = null) {
    private data class Glyph(val src: Rect, val width: Int, val height: Int, val advance: Int)
    private val stock: Bitmap = assets.open("bitmap_text/$name.png").use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
            ?: error("Impossibile leggere bitmap_text/$name.png")
    }
    private val highDensity: Bitmap? = faithfulAtlas?.let { path ->
        try {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
            assets.open(path).use { BitmapFactory.decodeStream(it, null, size) }
            if (size.outWidth != stock.width * 4 || size.outHeight != stock.height * 4 ||
                size.outMimeType != "image/png") null
            else assets.open(path).use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
            }?.let { if (it.hasAlpha()) it else { it.recycle(); null } }
        } catch (_: java.io.IOException) { null }
    }
    private val atlas = highDensity ?: stock
    private val density = if (highDensity == null) 1 else 4
    private val metadata = JSONObject(assets.open("bitmap_text/$name.json").bufferedReader().use { it.readText() })
    val height: Int = metadata.getInt("height")
    private val spacing = metadata.optInt("spacing", 0)
    private val glyphs = metadata.getJSONArray("glyphs").let { array ->
        Array(array.length()) { i ->
            val g = array.getJSONObject(i)
            val x = g.getInt("x"); val y = g.getInt("y")
            val w = g.getInt("width"); val h = g.getInt("height")
            Glyph(Rect(x * density, y * density, (x+w) * density, (y+h) * density),
                w, h, g.getInt("advance"))
        }
    }
    private val paint = Paint().apply { isFilterBitmap = density > 1; isAntiAlias = false; isDither = false }
    private val dest = RectF()

    private fun glyph(c: Char): Glyph {
        // lettere accentate italiane -> lettera base (il font copre solo ASCII)
        val ch = when (c) { 'à', 'á' -> 'a'; 'è', 'é' -> 'e'; 'ì', 'í' -> 'i'; 'ò', 'ó' -> 'o'; 'ù', 'ú' -> 'u'; 'À' -> 'A'; 'È', 'É' -> 'E'; else -> c }
        return glyphs[if (ch.code in 32..126) ch.code - 32 else '?'.code - 32]
    }

    fun measure(value: String, scale: Float = 1f): Float = value.sumOf { glyph(it).advance + spacing } * scale

    /** y = bordo superiore del testo. */
    fun draw(canvas: Canvas, value: String, x: Float, y: Float, scale: Float = 1f, centered: Boolean = false, alpha: Int = 255) {
        paint.alpha = alpha.coerceIn(0, 255)
        var left = if (centered) x - measure(value, scale) / 2f else x
        for (c in value) {
            val g = glyph(c)
            dest.set(left, y, left + g.width * scale, y + g.height * scale)
            canvas.drawBitmap(atlas, g.src, dest, paint)
            left += (g.advance + spacing) * scale
        }
    }
}
