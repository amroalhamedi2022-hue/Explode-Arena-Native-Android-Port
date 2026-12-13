package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import org.json.JSONObject

/** Tileset 8x8 estratto dal gioco originale (tiles_arena.png, 32 tile per riga). */
class TileSet(assets: AssetManager, file: String) {
    val bitmap: Bitmap = assets.open(file).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!!.apply { density = Bitmap.DENSITY_NONE } }
    private val cols = bitmap.width / TILE
    private val src = Rect()
    private val dst = Rect()

    fun draw(canvas: Canvas, value: Int, x: Int, y: Int, paint: Paint) {
        val index = value and 0x0FFF
        src.set((index % cols) * TILE, (index / cols) * TILE, (index % cols) * TILE + TILE, (index / cols) * TILE + TILE)
        dst.set(x, y, x + TILE, y + TILE)
        val flipH = (value and 0x4000) != 0
        val flipV = (value and 0x2000) != 0
        if (!flipH && !flipV) {
            canvas.drawBitmap(bitmap, src, dst, paint)
        } else {
            canvas.save()
            canvas.scale(if (flipH) -1f else 1f, if (flipV) -1f else 1f, x + TILE / 2f, y + TILE / 2f)
            canvas.drawBitmap(bitmap, src, dst, paint)
            canvas.restore()
        }
    }

    companion object { const val TILE = 8 }
}

class Layer(val type: Int, val x: Int, val y: Int, val w: Int, val h: Int, val tiles: IntArray) {
    fun tileAt(col: Int, row: Int): Int =
        if (col in 0 until w && row in 0 until h) tiles[row * w + col] else -1
}

/** Oggetto del livello originale: 63 partenza, 66 alieno, 68 chiave, 69 cancello, 64 teletrasporto, 71 piattaforma rotante. */
class LevelObject(val kind: Int, val x: Int, val y: Int, val key: Int = 0, val exit: Boolean = false, val id: Int = 0, val enemyType: Int = 7, val enemyVariant: Int = 0, val enemyController: Int = 0, val enemyResetPosition: Boolean = false) {
    val cx get() = x / Level.CELL
    val cy get() = y / Level.CELL
}

/**
 * Livello originale convertito: strati di tile + griglia di gioco a celle 16x16
 * (0 = libero, 1 = muro, 2 = blocco distruttibile).
 */
class Level(
    val index: Int,
    val width: Int, val height: Int,
    val layers: List<Layer>, val objects: List<LevelObject>,
    val gridW: Int, val gridH: Int, val grid: IntArray,
    private val brickLayers: Set<Int>,
    val music: Int = 0,
    /** Probabilità di bonus del livello (intestazione originale, offset 0x50). */
    val bonusChance: Int = 59,
    internal val sourceSha256: String? = null,
) {
    private var brickArt: ArenaBrickArt? = null

    fun cell(cx: Int, cy: Int): Int =
        if (cx in 0 until gridW && cy in 0 until gridH) grid[cy * gridW + cx] else WALL

    // The caller enables contacts only for registered maps. The first three
    // share compact earth. The next three share a worn courtyard tile family.
    internal fun isDustyFootContact(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f ||
            x >= width || y >= height || cell(x.toInt()/CELL, y.toInt()/CELL) != FREE) return false
        val base = layers.firstOrNull() ?: return false
        val raw = base.tileAt((x.toInt()-base.x)/TileSet.TILE, (y.toInt()-base.y)/TileSet.TILE)
        if (raw < 0) return false
        val id = raw and 4095
        when (index) {
            20, 21, 26, 27, 33, 35 -> if (!ArenaBrickArt.isBattle(this)) return false
            in 0..2 -> if (id !in 649..740) return false
            in 3..5 -> if (id !in 115..206) return false
            else -> return false
        }
        // Another visible layer may cover this floor with timber, raised stone or decoration.
        for (i in 1 until layers.size) {
            if (i in brickLayers) continue // collision tests a still-active brick above
            val layer = layers[i]
            val lx = x.toInt()-layer.x
            val ly = y.toInt()-layer.y
            if (lx >= 0 && ly >= 0 && layer.tileAt(lx/TileSet.TILE, ly/TileSet.TILE) > 0) return false
        }
        return true
    }

    fun setCell(cx: Int, cy: Int, v: Int) {
        if (cx in 0 until gridW && cy in 0 until gridH) grid[cy * gridW + cx] = v
    }

    /** Disegna lo sfondo fisso (tutti gli strati tranne i blocchi distruttibili). */
    fun prerender(tileSet: TileSet): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)
        val paint = Paint().apply { isFilterBitmap = false }
        layers.forEachIndexed { i, layer ->
            if (i in brickLayers) return@forEachIndexed
            for (row in 0 until layer.h) for (col in 0 until layer.w) {
                val v = layer.tiles[row * layer.w + col]
                if (v >= 0) tileSet.draw(canvas, v, layer.x + col * TileSet.TILE, layer.y + row * TileSet.TILE, paint)
            }
        }
        return bmp
    }

    /** Only a verified and loaded steel sprite can receive the extra steel glint. */
    internal fun meadowGrassContact(cx: Int, cy: Int) = brickArt?.meadowGrassContact(cx, cy) == true

    internal fun isSteelBrick(cx: Int, cy: Int) = brickArt?.isSteel(cx, cy) == true

    /** Disegna un blocco distruttibile (2x2 tile) se la cella lo contiene ancora. */
    fun drawBrick(c: Canvas, tileSet: TileSet, cx: Int, cy: Int, paint: Paint) {
        if (brickArt?.draw(c, cx, cy, paint) == true) return
        for (li in brickLayers) {
            val l = layers[li]
            for (dy in 0..1) for (dx in 0..1) {
                val col = cx * 2 + dx - l.x / TileSet.TILE
                val row = cy * 2 + dy - l.y / TileSet.TILE
                val v = l.tileAt(col, row)
                if (v > 0) tileSet.draw(c, v, cx * CELL + dx * TileSet.TILE, cy * CELL + dy * TileSet.TILE, paint)
            }
        }
    }

    companion object {
        const val CELL = 16
        const val FREE = 0; const val WALL = 1; const val BRICK = 2

        fun load(assets: AssetManager, index: Int, previewRedesign: Boolean = false): Level {
            val bytes = assets.open(java.lang.String.format(java.util.Locale.ROOT, "levels/lvl%03d.json", index)).use { it.readBytes() }
            val json = JSONObject(bytes.decodeToString())
            val layers = mutableListOf<Layer>()
            val ja = json.getJSONArray("layers")
            for (i in 0 until ja.length()) {
                val l = ja.getJSONObject(i)
                val t = l.getJSONArray("tiles")
                val tiles = IntArray(t.length()) { t.getInt(it) }
                layers += Layer(l.getInt("type"), l.getInt("x"), l.getInt("y"), l.getInt("w"), l.getInt("h"), tiles)
            }
            val objects = mutableListOf<LevelObject>()
            val oa = json.getJSONArray("objects")
            for (i in 0 until oa.length()) {
                val o = oa.getJSONObject(i)
                objects += LevelObject(o.getInt("kind"), o.getInt("x"), o.getInt("y"),
                    o.optInt("key", 0), o.optInt("exit", 0) != 0, o.optInt("id", 0), o.optInt("enemyType", 7), o.optInt("enemyVariant", 0), o.optInt("enemyController", 0), o.optBoolean("enemyResetPosition", false))
            }
            val g = json.getJSONArray("grid")
            val grid = IntArray(g.length()) { g.getInt(it) }
            val bl = json.getJSONArray("brickLayers")
            val bricks = (0 until bl.length()).map { bl.getInt(it) }.toSet()
            return Level(index, json.getInt("width"), json.getInt("height"), layers, objects,
                json.getInt("gridW"), json.getInt("gridH"), grid, bricks, json.optInt("music", 0), json.optInt("bonusChance", 59),
                ArenaRasterSpec.fingerprint(bytes)).apply {
                brickArt = ArenaBrickArt.load(assets, this, brickLayers, previewRedesign)
            }
        }

        fun count(assets: AssetManager): Int = assets.list("levels")?.count(ArenaRasterSpec::isLevelFilename) ?: 0

        /** Livelli 0-17: avventura (chiavi, cancelli, uscita). Livelli 18-40: arene per la battaglia. */
        val ADVENTURE_LEVELS = ArenaCatalog.adventure
        val BATTLE_LEVELS = ArenaCatalog.battle
        /** Queste due arene originali hanno solo due partenze. */
        fun maxCpus(index: Int): Int = ArenaCatalog.maxCpus(index)
        /** Arene con le due basi (oggetti 64): giocabili a ruba bandiera. */
        // Original object 71 on a free cell; flag 0x04 suggests Domination support.
        val DOMINATION_LEVELS = ArenaCatalog.domination
        val CTF_LEVELS = ArenaCatalog.ctf
    }
}
