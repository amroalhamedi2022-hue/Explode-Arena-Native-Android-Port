package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import org.json.JSONObject
import org.json.JSONException

/**
 * Font bitmap originali estratti da menu.nps / explode.nps (ASCII 32..126).
 * menu_0/game_0 = piccolo bianco (10 px), menu_1/game_1 = grande dorato (18 px).
 */
class OriginalBitmapText(assets: AssetManager, name: String, faithfulAtlas: String? = null) {
    private data class Glyph(val src: Rect, val width: Int, val height: Int, val advance: Int)
    private data class Atlas(val bitmap: Bitmap, val density: Int, val placement: List<Pair<Int,Int>>?)
    private val metadata = JSONObject(assets.open("bitmap_text/$name.json").bufferedReader().use { it.readText() })
    val height: Int = metadata.getInt("height")
    private val spacing = metadata.optInt("spacing", 0)
    private val entries = metadata.getJSONArray("glyphs")

    private fun bounds(assets: AssetManager, path: String): BitmapFactory.Options =
        BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
            assets.open(path).use { BitmapFactory.decodeStream(it,null,this) }
        }

    private fun read(assets: AssetManager, path: String): Bitmap? =
        assets.open(path).use {
            BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inScaled=false })
        }

    private fun authored(assets: AssetManager, path: String, legacyStock: String): Atlas? {
        try {
            val b=bounds(assets,path)
            if (b.outMimeType!="image/png" || b.outWidth !in 1..4096 || b.outHeight !in 1..4096 ||
                b.outWidth.toLong()*b.outHeight>1_500_000) return null
            val positions = if (path.startsWith("bitmap_text/faithful-hd/")) {
                val index=JSONObject(assets.open(path.removeSuffix(".png")+".json").bufferedReader().use{it.readText()})
                if(index.getInt("density")!=4) return null
                val source=index.getJSONArray("source")
                if(source.length()!=entries.length()) return null
                List(source.length()) { i ->
                    val origin=source.getJSONArray(i)
                    val x=origin.getInt(0);val y=origin.getInt(1)
                    val g=entries.getJSONObject(i)
                    if(x !in 0..b.outWidth || y !in 0..b.outHeight ||
                        g.getInt("width")*4>b.outWidth-x || g.getInt("height")*4>b.outHeight-y) return null
                    x to y
                }
            } else {
                val original=bounds(assets,legacyStock)
                if(b.outWidth!=original.outWidth*4 || b.outHeight!=original.outHeight*4) return null
                null
            }
            val image=read(assets,path) ?: return null
            return if(image.hasAlpha()) Atlas(image,4,positions) else {image.recycle();null}
        } catch (_: java.io.IOException) { return null }
          catch (_: JSONException) { return null }
    }

    private val stockPath="bitmap_text/$name.png"
    private val art=faithfulAtlas?.let { authored(assets,it,stockPath) }
        ?: Atlas(requireNotNull(read(assets,stockPath)) { "Cannot read $stockPath" },1,null)
    private val atlas=art.bitmap
    private val density=art.density
    private val glyphs=Array(entries.length()) { i ->
        val g=entries.getJSONObject(i)
        val location=art.placement?.get(i)
        val x=location?.first ?: g.getInt("x")*density
        val y=location?.second ?: g.getInt("y")*density
        val w=g.getInt("width");val h=g.getInt("height")
        Glyph(Rect(x,y,x+w*density,y+h*density),w,h,g.getInt("advance"))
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
