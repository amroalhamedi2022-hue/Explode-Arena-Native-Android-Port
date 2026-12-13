package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.IOException

/** A wholly redrawn breakable cell, never part of the fixed scenery or collision grid. */
internal class ArenaBrickArt private constructor(
    private val bitmaps: List<List<Bitmap>>,
    private val cells: IntArray,
    private val steelIndex: Int,
    private val width: Int,
    private val height: Int,
    private val foregroundGrass: Bitmap?,
    private val grassContacts: BooleanArray,
) {
    private val dest = Rect()
    private val filtered = Paint()

    fun isSteel(cx: Int, cy: Int): Boolean =
        steelIndex >= 0 && cx in 0 until width && cy in 0 until height &&
            cells[cy * width + cx] == steelIndex

    internal fun meadowGrassContact(cx: Int, cy: Int): Boolean =
        foregroundGrass != null && cx in 0 until width && cy in 0 until height &&
            grassContacts[cy * width + cx]

    fun draw(canvas: Canvas, cx: Int, cy: Int, paint: Paint): Boolean {
        if (cx !in 0 until width || cy !in 0 until height) return false
        val family = bitmaps.getOrNull(cells[cy * width + cx]) ?: return false
        val hash = (cx * 73856093) xor (cy * 19349663)
        val bitmap = family[(hash ushr 7) % family.size]
        val x = cx * Level.CELL
        val y = cy * Level.CELL
        dest.set(x, y, x + Level.CELL, y + Level.CELL)
        filtered.set(paint)
        filtered.isFilterBitmap = true
        filtered.isAntiAlias = true
        canvas.drawBitmap(bitmap, null, dest, filtered)
        // Registered living stone only, physically in front of its base; cell bounds
        // protect the adjacent lane and prevent the tuft from covering another prop.
        val grass = foregroundGrass
        if (grass != null && meadowGrassContact(cx, cy)) {
            // Fixed world-space variation. Neighboring stones need not repeat
            // the same tuft even on a checkerboard of odd grid coordinates.
            val seed = hash
            val w = 9 + ((seed ushr 7) and 3)
            val h = 6 + ((seed ushr 12) % 4)
            val left = x + 1 + (seed ushr 16) % (15 - w)
            dest.set(left, y + 16 - h, left + w, y + 16)
            canvas.drawBitmap(grass, null, dest, filtered)
        }
        return true
    }

    companion object {
        internal const val STAGE_SHA = "cf275564fc3be443852ce5c8f039a9070d4f451128125b13b6672a54590d79e9"
        internal const val STAGE02_SHA = "abccb9af7b4f8a6c6f46dff64e1f88a4bc694afd9d25d9867dc3aa33b528bd8a"
        internal const val STAGE03_SHA = "ad6ee6c67becfe5a57df928d1e11defe7326e00afaa199a016acf3bc4e2ec024"
        internal const val STAGE04_SHA = "b0c6e5c4f3b797a32bba67e384d05499161ce6dcfd166a49b734f9297d835b9e"
        internal const val STAGE05_SHA = "72ff21af69899953212d00d2baeb9710626821cea93a6e09e02f89749295d8cf"
        internal const val STAGE06_SHA = "526fa9af150f3bb14874f83e59c0e2a4785a0e08d400819402e332f9b1a1f3fb"
        internal const val STAGE07_SHA = "3abc6bcfb0a55378f9e21df3ad72e6d2298a780e2f3145fd1fbf7dd35efe1346"
        internal const val STAGE08_SHA = "1b433d773529f4c1ea0ba9d03383cd7b09037410d29ad00b968edd9c0f76acdf"
        internal const val STAGE09_SHA = "30307091b1ca486b320785a90cd9d8f63b0d2b4c2d49351d64784c75bdb4aff1"
        internal const val STAGE10_SHA = "a0502d49fbf4a9bc83c26e613bdf145dea822a44fca94757c9afde19335bf7b9"
        internal const val STAGE11_SHA = "4feb2d4cff5950e67b603c704f251388a187b90b957caf2110c4c6e94179c958"
        internal const val STAGE12_SHA = "512bdecbd5577f42d9deb2a1741a58f1e2a998a1737fd00443853f23e80eb41d"
        internal const val STAGE13_SHA = "42e97aacf9902fe1ede889dc576e75c87b20bb052a12136ca911dd7a5045e3f9"
        internal const val STAGE14_SHA = "62dec709ada8ddae3844da77790e3688600ff05c94d584ceb2375d6246bc2989"
        internal const val STAGE15_SHA = "1558c19420e1d23291683055de04fce16872fd0a4f2a4629370b6d877d75b03a"
        internal const val STAGE16_SHA = "9df8de127959cffc37857e01bba9b2965fc0bcb52404bfbd3ec12a5a88ca9e17"
        internal const val STAGE17_SHA = "d8b3ae8f7db1ffb954847f4d44c5098a25ecaee3b91e72ae008f89de18dfb69e"
        internal const val STAGE18_SHA = "0702557088b4a048d5d4a6b79f1dbf611378952956c9d81668d782bb07fa888f"

        internal fun isLateAdventure(level: Level): Boolean = when (level.index) {
            14 -> level.sourceSha256 == STAGE15_SHA
            15 -> level.sourceSha256 == STAGE16_SHA
            16 -> level.sourceSha256 == STAGE17_SHA
            17 -> level.sourceSha256 == STAGE18_SHA
            else -> false
        }

        private const val STAGE02_BRICK = "levels/hd/lvl001/brick-faithful.png"
        private const val IMAGE = "levels/hd/lvl000/brick-0751-0752-0766-0767.png"
        private const val FAITHFUL_IMAGE = "levels/hd/lvl000/brick-faithful.png"
        private const val PIXELS = 128 // 8× a logical 16 px cell
        private data class Art(val path: String, val tiles: IntArray)
        private fun shared(path: String) = listOf(Art(path, intArrayOf(751, 752, 766, 767)))
        private val sunstone = Art("levels/hd/lvl003/sunstone.png", intArrayOf(219, 220, 229, 230))
        private val fieldstone = Art("levels/hd/lvl003/fieldstone.png", intArrayOf(558, 559, 574, 575))
        private val slateShard = Art("levels/hd/lvl005/slate-shard.png", intArrayOf(103, 104, 113, 114))
        private val steelDiamond = Art("levels/hd/lvl010/steel-diamond.png", intArrayOf(1056, 1057, 1066, 1067))
        private val tealCluster = Art("levels/hd/lvl012/teal-cluster.png", intArrayOf(944, 945, 954, 955))
        private val meadow = listOf(Art("levels/hd/lvl003/sunstone-clean.png", sunstone.tiles),
            Art("levels/hd/lvl003/fieldstone-weathered.png", fieldstone.tiles))
        private val weathered = meadow[1]
        private val enamel = meadow[0]
        private const val MEADOW_GRASS = "levels/hd/lvl003/ground-foreground.png"

        private val pewter = Art("levels/battle/pewter.png", intArrayOf(1292, 1293, 1302, 1303))
        private val brass = Art("levels/battle/brass.png", intArrayOf(1176, 1177, 1186, 1187))
        private val island = listOf(
            Art("levels/battle/cedar.png", intArrayOf(1432, 1433, 1446, 1447)),
            Art("levels/battle/split.png", intArrayOf(1434, 1435, 1448, 1449)),
            Art("levels/battle/garnet.png", intArrayOf(1460, 1461, 1472, 1473)),
            Art("levels/battle/ochre.png", intArrayOf(1482, 1483, 1492, 1493)),
        )
        private val battleHashes = arrayOf(
        "6a26c38a3f1af1e4bd39238855fc09abaabc60a621cc949e0ba67f35f3714fc9", // lvl018
        "5fbd5c88218599cef106f16a4b1382b7c35af5fcec19190a6e0ae186ce72ca0f", // lvl019
        "f04d1a32213393c77a906ffc3f3ab25ff8e2b41adf2754507cdf2d14a6f83e2b", // lvl020
        "63ae7a9e0db6e56028b3ca6e815d98b2fcd0fec8d3c7b6a830c030255637a8c8", // lvl021
        "6dbcbd8037ab38361dc3de72714e891d2975826181574d1bdcab30144be9589e", // lvl022
        "42dccc9a95851eeefd04791e0fcda9a3deb25462aee7c6432ac9dc5fde7e159d", // lvl023
        "7d87ee702baa0cbabe67f297b25e78646b4e62ec14bf1960cf862d927e5e85af", // lvl024
        "c5500d355fecc6e4aa5361002c085eac7ae680eb314df1d39088e037ced2a566", // lvl025
        "dd544a86f3a240540276243922d4d0988189b91bd6a821f3c92400c60fd9c28d", // lvl026
        "16535e83c062b9cf7f8c336926814249ab576ba521c6cafef104f01e73f9ad80", // lvl027
        "7465d0202108175e61104c21109574b52cc0ae3d23e62d133c0f0bd22c050d82", // lvl028
        "c0306a185bbbbdbd8d83312b368df4647a01e99cc23ae34567d00ea3ee70bd9e", // lvl029
        "060e89ef9fb5165ebb1769b280149ff1efa82ba76091438ec1bf8f0312e38ed6", // lvl030
        "b229889967dbfc3270e360c2659648ff747c50d1e99e836acebab102605ef9cf", // lvl031
        "8028097a89586b63f7e9b17b6124dc3f910f184f7c4f56257f013f374c5e7406", // lvl032
        "8e1adcda22216129f3bc6a29c5c03670f91391671188cf40f009c79e00b605c4", // lvl033
        "ac775dc227a02f1f0ada19496e5e5d426d2b759983aa1d7681a70e0ab3c02208", // lvl034
        "7c89dd61155eb1a7f266adc2edeb9b7ebf371288faf0acfb6339774f0fdd21ae", // lvl035
        "481f7b23eb221303d2bffad6e937730ad23dd202c339832e113ca95499f67ff3", // lvl036
        "014bd3bdb1301ebf95a61c7bbe939a04766e66cb692dcf3ee4f1a7af6bb69e63", // lvl037
        "0fe838a0938df31fbff49725aa25a0bbe78fdcaa1bd9db654f962a1e2997b2df", // lvl038
        "a681395db2e915ca7870651aa7829a140468f031d2fbee89bfc6dcccda97bd0f", // lvl039
        "1fe5c97c072adb2329684359c9a2616cc05d4ad53bc19ac03b5f16ad0fd0104d", // lvl040
        )
        fun isBattle(level: Level) = level.index in 18..40 &&
            level.sourceSha256 == battleHashes[level.index - 18]

        fun load(assets: AssetManager, level: Level, brickLayers: Set<Int>,
                 previewRedesign: Boolean): ArenaBrickArt? {
            val materials = when {
                level.index == 0 && level.sourceSha256 == STAGE_SHA -> shared(if (previewRedesign) IMAGE else FAITHFUL_IMAGE)
                level.index == 1 && level.sourceSha256 == STAGE02_SHA -> shared(STAGE02_BRICK)
                level.index == 2 && level.sourceSha256 == STAGE03_SHA -> shared(STAGE02_BRICK)
                level.index == 3 && level.sourceSha256 == STAGE04_SHA -> meadow
                level.index == 4 && level.sourceSha256 == STAGE05_SHA -> listOf(enamel)
                level.index == 5 && level.sourceSha256 == STAGE06_SHA ->
                    listOf(slateShard)
                level.index == 6 && level.sourceSha256 == STAGE07_SHA -> listOf(weathered)
                level.index == 7 && level.sourceSha256 == STAGE08_SHA -> listOf(weathered)
                level.index == 8 && level.sourceSha256 == STAGE09_SHA -> listOf(weathered, slateShard)
                level.index == 9 && level.sourceSha256 == STAGE10_SHA -> listOf(weathered)
                level.index == 10 && level.sourceSha256 == STAGE11_SHA -> listOf(steelDiamond, weathered)
                level.index == 11 && level.sourceSha256 == STAGE12_SHA -> listOf(steelDiamond)
                level.index == 12 && level.sourceSha256 == STAGE13_SHA -> listOf(steelDiamond, tealCluster)
                level.index == 13 && level.sourceSha256 == STAGE14_SHA -> listOf(steelDiamond)
                !previewRedesign && isBattle(level) -> when (level.index) {
                    18,23,24,28,31,39 -> listOf(slateShard)
                    19,36 -> shared(STAGE02_BRICK)
                    20,21,27,35 -> meadow
                    22,32 -> listOf(enamel)
                    25,30 -> listOf(pewter)
                    26,33 -> listOf(brass)
                    37,38,40 -> island
                    29 -> listOf(steelDiamond)
                    34 -> listOf(tealCluster)
                    else -> return null
                }
                !previewRedesign && isLateAdventure(level) -> shared(STAGE02_BRICK)
                else -> return null
            }
            val layer = level.layers.getOrNull(brickLayers.singleOrNull() ?: return null) ?: return null
            val matches = IntArray(level.gridW * level.gridH) { i ->
                val col = (i % level.gridW) * 2 - layer.x / TileSet.TILE
                val row = (i / level.gridW) * 2 - layer.y / TileSet.TILE
                materials.indexOfFirst { material ->
                    material.tiles.indices.all { layer.tileAt(col + it % 2, row + it / 2) == material.tiles[it] }
                }
            }
            if (!matches.any { it >= 0 }) return null
            val bitmaps = mutableListOf<List<Bitmap>>()
            for (material in materials) {
                val family = readFamily(assets, material.path)
                if (family.isEmpty()) {
                    bitmaps.forEach { familyToFree -> familyToFree.forEach { it.recycle() } }
                    return null
                }
                bitmaps.add(family)
            }
            val fieldIndex = materials.indexOf(weathered)
            val grass = if (fieldIndex >= 0) readBrick(assets, MEADOW_GRASS) else null
            val contacts = if (grass == null) BooleanArray(0) else BooleanArray(matches.size) { i ->
                if (matches[i] != fieldIndex) false // the blue objects are indoors
                else {
                    val x = (i % level.gridW) * Level.CELL + 8
                    val y = (i / level.gridW) * Level.CELL + 14
                    // Exact source grass base + no decoration above the footprint.
                    val base = level.layers[0].tileAt(x / TileSet.TILE, y / TileSet.TILE)
                    base >= 0 && (base and 4095) in 454..545 &&
                        level.layers.indices.drop(1).none { li ->
                            if (li in brickLayers) false else {
                                val l = level.layers[li]
                                val lx = x - l.x; val ly = y - l.y
                                lx >= 0 && ly >= 0 && l.tileAt(lx / TileSet.TILE, ly / TileSet.TILE) > 0
                            }
                        }
                }
            }
            return ArenaBrickArt(bitmaps, matches, materials.indexOf(steelDiamond), level.gridW, level.gridH,
                grass, contacts)
        }

        // A source-only build still has the original complete sprite. Never
        // allow a partial family to make a damaged resource affect placement.
        private fun readFamily(assets: AssetManager, image: String): List<Bitmap> {
            val frames = ArrayList<Bitmap>(4)
            for (i in 0 until 4) {
                val path = image.removeSuffix(".png") + "-$i.png"
                val variant = readBrick(assets, path, image)
                if (variant == null) {
                    frames.forEach { it.recycle() }
                    return listOfNotNull(readBrick(assets, image))
                }
                frames.add(variant)
            }
            return frames
        }

        private fun readBrick(assets: AssetManager, image: String, original: String = image): Bitmap? {
            return try {
                val edge = if (original.endsWith("/fieldstone-weathered.png")) 256 else PIXELS
                val bounds = BitmapFactory.Options().apply { inScaled = false; inJustDecodeBounds = true }
                assets.open(image).use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outMimeType != "image/png" || bounds.outWidth != edge || bounds.outHeight != edge) return null
                val options = BitmapFactory.Options().apply { inScaled = false }
                val bmp = assets.open(image).use { BitmapFactory.decodeStream(it, null, options) } ?: return null
                if (bmp.width != edge || bmp.height != edge || !bmp.hasAlpha()) {
                    bmp.recycle()
                    return null
                }
                // Standalone textures never share an edge with another frame.
                bmp.setHasMipMap(true)
                bmp
            } catch (_: IOException) { null }
        }
    }
}
