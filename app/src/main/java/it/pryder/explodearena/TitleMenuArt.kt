package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.util.zip.CRC32
import org.json.JSONObject

/** One validated 4× pack. Originals remain the fallback and the source of all coordinates. */
internal class TitleMenuArt private constructor(val sky: Bitmap, val logo: Bitmap, val bomb: Bitmap) {
    internal fun forScreen(index: Int, definition: JSONObject): Map<Int, Bitmap> {
        val expected = when (index) {
            10 -> mapOf(0 to 0x3805387eL, 1 to 0xa24e3c9eL, 3 to 0x250539f7L)
            3 -> mapOf(0 to 0x3805387eL, 3 to 0x2be717f3L)
            else -> return emptyMap()
        }
        val layers = definition.getJSONArray("layers")
        if (expected.any { (i, fingerprint) ->
                i >= layers.length() || checksum(layers.getJSONObject(i)) != fingerprint
            }) return emptyMap()
        return if (index == 10) mapOf(0 to sky, 1 to logo, 3 to bomb)
        else mapOf(0 to sky, 3 to bomb)
    }

    companion object {
        private fun checksum(layer: JSONObject): Long {
            val crc = CRC32()
            fun putInt(v: Int) { for (bits in 24 downTo 0 step 8) crc.update((v ushr bits) and 255) }
            for (key in listOf("x", "y", "w", "h")) putInt(layer.getInt(key))
            val tiles = layer.getJSONArray("tiles")
            for (i in 0 until tiles.length()) putInt(tiles.getInt(i))
            return crc.value
        }

        fun load(assets: AssetManager): TitleMenuArt? {
            val loaded = mutableListOf<Bitmap>()
            fun read(name: String, w: Int, h: Int, alpha: Boolean): Bitmap? {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
                assets.open("menu/faithful-hd/$name.png").use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth != w * 4 || bounds.outHeight != h * 4 || bounds.outMimeType != "image/png") return null
                return assets.open("menu/faithful-hd/$name.png").use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
                }?.also { loaded += it }?.takeIf { !alpha || it.hasAlpha() }
            }
            val pack = try {
                val sky=read("sky",176,208,false)
                val logo=read("logo",176,64,true)
                val bomb=read("bomb",176,216,true)
                if (sky!=null && logo!=null && bomb!=null) TitleMenuArt(sky,logo,bomb) else null
            } catch (_: java.io.IOException) { null }
            if (pack == null) loaded.forEach(Bitmap::recycle)
            return pack
        }
    }
}
