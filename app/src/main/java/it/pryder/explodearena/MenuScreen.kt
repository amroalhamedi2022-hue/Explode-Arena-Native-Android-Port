package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.PorterDuffXfermode
import kotlin.math.roundToInt
import org.json.JSONObject

/**
 * Schermata di menu originale (menu.lvlNNN): strati di tile 176x208.
 * Ogni strato è pre-disegnato in una bitmap; gli strati dopo lo sfondo
 * entrano scorrendo, come nelle animazioni del gioco originale.
 */
internal class MenuScreen(assets: AssetManager, tiles: TileSet, private val index: Int, artwork: TitleMenuArt? = null) {
    private class Part(val bmp: Bitmap, val x: Int, val y: Int)
    private val parts = mutableListOf<Part>()

    private val hdParts: Map<Int, Bitmap>

    init {
        val json = JSONObject(assets.open("menu/menu%03d.json".format(index)).bufferedReader().use { it.readText() })
        hdParts = artwork?.forScreen(index,json) ?: emptyMap()
        val ja = json.getJSONArray("layers")
        val paint = Paint().apply { isFilterBitmap = false }
        for (i in 0 until ja.length()) {
            val l = ja.getJSONObject(i)
            val w = l.getInt("w"); val h = l.getInt("h")
            val t = l.getJSONArray("tiles")
            val bmp = Bitmap.createBitmap(w * TileSet.TILE, h * TileSet.TILE, Bitmap.Config.ARGB_8888).apply { density = Bitmap.DENSITY_NONE }
            val c = Canvas(bmp)
            for (r in 0 until h) for (col in 0 until w) {
                val v = t.getInt(r * w + col)
                if (v >= 0) tiles.draw(c, v, col * TileSet.TILE, r * TileSet.TILE, paint)
            }
            parts += Part(bmp, l.getInt("x"), l.getInt("y"))
        }
    }

    /** Disegna la schermata in coordinate originali (176x208); t = secondi dall'apertura. */
    fun draw(c: Canvas, t: Float, paint: Paint) {
        c.drawColor(Color.BLACK)
        parts.forEachIndexed { i, p ->
            var dx = 0f
            if (i > 0) {
                val k = ((t - i * 0.07f) / 0.45f).coerceIn(0f, 1f)
                val ease = 1f - (1f - k) * (1f - k) * (1f - k)
                dx = (1f - ease) * (if (i % 2 == 0) 200f else -200f)
            }
            c.drawBitmap(p.bmp, (p.x + dx).roundToInt().toFloat(), p.y.toFloat(), paint)
        }
    }

    // Reusable native-resolution software canvas. The animated additive light is the
    // same original tile layer, translated along the wick rather than baked into a PNG.
    private val originalLayout: Bitmap by lazy {
        Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).apply { density = Bitmap.DENSITY_NONE }
    }
    private val originalCanvas by lazy { Canvas(originalLayout) }
    private val normal = Paint().apply { isFilterBitmap = false; isAntiAlias = false; isDither = false }
    private val additive = Paint(normal).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val translucentBars = mutableMapOf<Int, Bitmap>()
    private fun translucentBar(n: Int): Bitmap = translucentBars.getOrPut(n) {
        val bmp = parts[n].bmp
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        for (i in px.indices) {
            val v = px[i]
            if (maxOf(Color.red(v), Color.green(v), Color.blue(v)) < 16)
                px[i] = (v and 0x00ffffff) or ((Color.alpha(v) / 2) shl 24)
        }
        Bitmap.createBitmap(px, bmp.width, bmp.height, Bitmap.Config.ARGB_8888).apply { density = Bitmap.DENSITY_NONE }
    }
    private val hdPaint = Paint(normal).apply { isFilterBitmap = true }
    private val hdDestination = Rect()
    private fun part(target: Canvas, n: Int, x: Int = parts[n].x, y: Int = parts[n].y,
                     add: Boolean = false, bar: Boolean = false, alpha: Int = 255) {
        val hd = if (hdParts.isNotEmpty() && !add && !bar) hdParts[n] else null
        val paint = if (add) additive else if (hd != null) hdPaint else normal
        paint.alpha = alpha
        if (hd != null) {
            val p = parts[n].bmp
            hdDestination.set(x,y,x+p.width,y+p.height)
            target.drawBitmap(hd,null,hdDestination,paint)
        } else {
            // Filter only lighting when composing a high-density screen; exact base layout stays stock.
            paint.isFilterBitmap = add && hdParts.isNotEmpty()
            target.drawBitmap(if (bar) translucentBar(n) else parts[n].bmp, x.toFloat(), y.toFloat(), paint)
            paint.isFilterBitmap = false
        }
        paint.alpha = 255
    }
    private val sparkRect = Rect()
    private fun movingLight(target: Canvas, light: Int, bomb: Int, seconds: Float, spark: Anim, x: Int = parts[bomb].x,
                            y: Int = parts[bomb].y, cropped: Boolean = false) {
        val p = MenuMotion.largeFuse(seconds, x, y, cropped)
        // Bright centre measured on the original additive tile layer (160x192).
        part(target, light, p.x - 78, p.y - 90, add = true, alpha = p.alpha)
        // Eight-frame original spark, drawn in native pixels at half size.
        sparkRect.set(p.x - 8, p.y - 8, p.x + 8, p.y + 8)
        additive.alpha = p.alpha
        spark.drawIn(target, MenuMotion.frame(seconds, spark.frames), sparkRect, additive)
        additive.alpha = 255
    }
    fun drawOriginalLayout(c: Canvas, seconds: Float, paint: Paint, spark: Anim) {
        // Draw HD parts directly onto the existing clipped game Canvas. No full-screen HD
        // intermediate is allocated or recomposited before the real handset scaling.
        val authored = hdParts.isNotEmpty()
        val target = if (authored) c else originalCanvas
        if (!authored) target.drawColor(Color.BLACK)
        part(target,0)
        when (index) {
            10 -> { part(target,4, add = true); part(target,3); movingLight(target,2,3,seconds,spark); part(target,1) }
            3 -> { part(target,1, bar = true); part(target,3); movingLight(target,2,3,seconds,spark) }
            4 -> { part(target,1,112,65); part(target,2,bar=true); part(target,4,-43,39); movingLight(target,3,4,seconds,spark,-43,39,true) }
            5, 12 -> {
                part(target,1); part(target,2,bar=true); part(target,5)
                part(target,4,add=true)
                movingLight(target,3,5,seconds,spark,cropped=true)
            }
            else -> for (i in 1 until parts.size) part(target,i)
        }
        if (!authored) c.drawBitmap(originalLayout,0f,0f,paint)
    }

    companion object {
        const val W = 176
        const val H = 208
    }
}
