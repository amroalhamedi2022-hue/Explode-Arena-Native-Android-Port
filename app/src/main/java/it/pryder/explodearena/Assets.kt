package it.pryder.explodearena

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.util.Log
import org.json.JSONObject

/** Animazione originale: striscia orizzontale di frame + punto di ancoraggio. */
class Anim(val bitmap: Bitmap, val w: Int, val h: Int, val frames: Int, val ax: Int, val ay: Int) {
    private val src = Rect()
    private val dst = android.graphics.RectF()
    private val strip = SpriteStrip(w, h, frames)
    private val density = requireNotNull(strip.density(bitmap.width, bitmap.height)) { "Invalid sprite dimensions" }
    private val upscaledPaint by lazy { Paint() }

    // Sample each living atlas once, at the exact original pixel centers,
    // independent of HD density. Transparent padding never becomes a foot.
    private val footprints by lazy {
        val row = IntArray(bitmap.width)
        val coverage = BooleanArray(w*h*frames)
        for (y in 0 until h) {
            bitmap.getPixels(row,0,bitmap.width,0,y*density+density/2,bitmap.width,1)
            for (x in 0 until w*frames) {
                coverage[y*w*frames+x] = row[x*density+density/2] ushr 24 >= 128
            }
        }
        Array(frames) { frame ->
            SpriteFootprint.fromAlpha(w,h) { x,y -> coverage[y*w*frames+frame*w+x] }
        }
    }

    internal fun groundFootprint(frame: Int): SpriteFootprint? = footprints[strip.frame(frame)]

    private fun setSource(frame: Int) {
        val left = strip.frame(frame) * w * density
        src.set(left, 0, left + w * density, h * density)
    }

    private fun rasterPaint(paint: Paint): Paint {
        if (density == 1) return paint
        return upscaledPaint.apply {
            set(paint)
            isAntiAlias = true
            isFilterBitmap = true
        }
    }

    internal fun origin(value: Float, anchor: Int): Float =
        if (density == 1) (value - anchor).toInt().toFloat() else value - anchor

    /** Disegna il frame con l'ancoraggio sul punto (x, y) del livello. */
    fun draw(c: Canvas, frame: Int, x: Float, y: Float, paint: Paint) {
        setSource(frame)
        val left = origin(x, ax)
        val top = origin(y, ay)
        dst.set(left, top, left + w, top + h)
        c.drawBitmap(bitmap, src, dst, rasterPaint(paint))
    }

    /** Disegna il frame scalato dentro un rettangolo dello schermo (per i menu). */
    fun drawIn(c: Canvas, frame: Int, out: Rect, paint: Paint) {
        setSource(frame)
        c.drawBitmap(bitmap, src, out, rasterPaint(paint))
    }
}

class Assets(context: Context, internal val previewRedesign: Boolean = false) {
    private val am = context.assets
    private val meta = JSONObject(am.open("anim/meta.json").bufferedReader().use { it.readText() })
    private val cache = HashMap<String, Anim>()

    val tiles = TileSet(am, "tiles_arena.png")
    val menuTiles = TileSet(am, "tiles_menu.png")
    private val menuCache = HashMap<Int, MenuScreen>()
    private val titleMenuArt by lazy { TitleMenuArt.load(am) }
    internal fun menuScreen(i: Int): MenuScreen = menuCache.getOrPut(i) {
        MenuScreen(am, menuTiles, i, if (i==10 || i==3) titleMenuArt else null)
    }
    // Cosmetic menu sprites only. Keep the original assets with both frames and pulse
    // timing, and fall back as a family if either HD strip is unavailable.
    private val faithfulMenuAccents by lazy {
        val loaded = linkedMapOf<String, Anim>()
        for (name in listOf("menu_bomb", "menu_spark")) {
            val m = meta.getJSONObject(name)
            val geometry = SpriteStrip(m.getInt("w"),m.getInt("h"),m.getInt("frames"))
            val bmp = hdStrip("menu/vfx-hd/$name.png",geometry,6)
            if (bmp == null) {
                loaded.values.forEach { it.bitmap.recycle() }
                return@lazy emptyMap()
            }
            loaded[name] = Anim(bmp,geometry.width,geometry.height,geometry.frames,m.getInt("ax"),m.getInt("ay"))
        }
        loaded
    }
    internal fun menuAccent(name: String): Anim = faithfulMenuAccents[name] ?: anim(name)

    val levelCount = Level.count(am)

    fun anim(name: String, metaKey: String = name): Anim = cache.getOrPut(name) {
        val hd = if (previewRedesign && name == "bomb" && metaKey == name) "anim/hd/bomb.png" else null
        loadAnim(name, metaKey, hd)
    }

    /** One validated effect family for every registered map.
     * Keep the stage-specific preview and unregistered fallback untouched. */
    internal fun stageEffect(level: Level, mode: Mode, name: String): Anim {
        if (usesFaithfulArcadeArt(level, mode)) {
            if (name in faithfulFlameNames) return faithfulFlames[name] ?: anim(name)
            if (name == "brick_smoke") return faithfulBrickDust ?: anim(name)
        }
        return stageAnim(level, name)
    }

    /** Keep the stage-specific treatment out of the shared animation cache. */
    internal fun stageAnim(level: Level, name: String): Anim {
        if (level.index != 0 || level.sourceSha256 != ArenaBrickArt.STAGE_SHA) return anim(name)
        if (!previewRedesign) return anim(name)
        if (name !in stageOneSprites && name !in stageOneEffects) return anim(name)
        return cache.getOrPut("arcade01:$name") {
            loadAnim(name, name, "anim/hd/arcade01/$name.png", if (name in stageOneEffects) 4 else 8)
        }
    }

    private val faithfulStageOneTrophy by lazy {
        authoredStageStrip("trophy", "faithful-result/trophy", density = 8)
    }

    internal fun stageResultTrophy(g: Game): Anim? =
        if (g.won && usesFaithfulArcadeArt(g.level, g.mode)) faithfulStageOneTrophy else null

    // Both orientations are one family. Preserve the stock pair if either authored
    // strip is unavailable instead of mixing different material/shadow treatments.
    private val faithfulStageOneDoors by lazy {
        val horizontal = authoredStageStrip("door_h", "faithful-doors/door_h", density = 8)
        val vertical = authoredStageStrip("door_v", "faithful-doors/door_v", density = 8)
        if (horizontal != null && vertical != null) mapOf("door_h" to horizontal, "door_v" to vertical)
        else {
            horizontal?.bitmap?.recycle()
            vertical?.bitmap?.recycle()
            emptyMap()
        }
    }

    internal fun stageDoor(level: Level, mode: Mode, horizontal: Boolean): Anim {
        val name = if (horizontal) "door_h" else "door_v"
        return if (usesFaithfulArcadeArt(level, mode)) faithfulStageOneDoors[name] ?: anim(name)
        else stageAnim(level, name)
    }

    private val stageOneSprites = setOf("door_h", "door_v", "key")

    private val stageOneEffects = setOf("flame_center", "flame_up", "flame_v", "flame_down",
        "flame_left", "flame_h", "flame_right", "brick_smoke")

    private val faithfulFlameNames = stageOneEffects - "brick_smoke"

    // These are seven parts of one cross. Don't mix one HD arm with stock
    // neighbors if a strip is missing, damaged, or for a different atlas.
    private val faithfulFlames by lazy { flameFamily("plumes") ?: flameFamily("faithful-flame").orEmpty() }

    private fun flameFamily(folder: String): Map<String, Anim>? {
        val pack = LinkedHashMap<String, Anim>()
        for (name in faithfulFlameNames) {
            val strip = if (folder == "plumes") {
                hdStrip("anim/hd/arcade01/plumes/$name.png", SpriteStrip(16,16,28),8)
                    ?.let { Anim(it,16,16,28,8,8) }
            } else authoredStageStrip(name, "$folder/$name", density = 8)
            if (strip == null) {
                pack.values.forEach { it.bitmap.recycle() }
                return null
            }
            pack[name] = strip
        }
        return pack
    }

    private fun loadAnim(name: String, metaKey: String, hdPath: String?, density: Int = 8): Anim {
        val m = meta.getJSONObject(metaKey)
        val strip = SpriteStrip(m.getInt("w"), m.getInt("h"), m.getInt("frames"))
        val replacement = hdPath?.let { hdStrip(it, strip, density) }
        val bmp = replacement ?: am.open("anim/$name.png").use { BitmapFactory.decodeStream(it) }
        return Anim(bmp, strip.width, strip.height, strip.frames, m.getInt("ax"), m.getInt("ay"))
    }

    // Check dimensions and format before decoding and keep the original strip as a fallback.
    private fun hdStrip(path: String, strip: SpriteStrip, density: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        am.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outMimeType != "image/png" || strip.density(bounds.outWidth, bounds.outHeight) != density) null
        else am.open(path).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
        }?.let { bmp ->
            if (bmp.hasAlpha() && strip.density(bmp.width, bmp.height) == density) bmp
            else { bmp.recycle(); null }
        }
    } catch (_: java.io.IOException) { null }

    private val animationFiles by lazy { am.list("anim").orEmpty().toHashSet() }

    fun enemyAnim(name: String): Anim =
        anim(OriginalCharacterMotion.enemyAtlas(name) { "$it.png" in animationFiles })

    // ---------------- colori dei personaggi ----------------
    // Gli sprite dei personaggi sono mappe di indici (canale rosso = 0..15) nella palette
    // del giocatore: come nell'originale, 9 palette multicolore (menu.npp, righe 16-24).
    private val palJson = JSONObject(am.open("anim/player_palettes.json").bufferedReader().use { it.readText() })
    val playerPalettes: List<IntArray> = (0 until palJson.getJSONArray("players").length()).map { i ->
        val r = palJson.getJSONArray("players").getJSONArray(i)
        IntArray(r.length()) { android.graphics.Color.parseColor(r.getString(it)) }
    }

    private fun tinted(base: String, color: Int): Anim = cache.getOrPut("${base}_$color") {
        val m = meta.getJSONObject(base)
        val src = am.open("anim/${base}_idx.png").use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false; inPremultiplied = false })!!
        }
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        val pal = playerPalettes[color]
        for (i in px.indices) {
            val v = px[i]
            px[i] = if ((v ushr 24) < 128) 0 else pal[(v shr 16) and 0x0F]
        }
        val out = Bitmap.createBitmap(px, src.width, src.height, Bitmap.Config.ARGB_8888)
        Anim(out, m.getInt("w"), m.getInt("h"), m.getInt("frames"), m.getInt("ax"), m.getInt("ay"))
    }

    // The two authored strips are a single character skin. Never mix stock and HD
    // between a stop and a step, and don't overwrite the palette-indexed originals.
    private val stageOneWorkerMotion by lazy {
        val sources = listOf("worker", "original_1")
        val art = LinkedHashMap<String, Anim>()
        for (name in sources) {
            val replacement = authoredStageStrip(name, "worker/$name")
            if (replacement == null) {
                art.values.forEach { it.bitmap.recycle() }
                return@lazy emptyMap()
            }
            art[name] = replacement
        }
        art
    }

    private fun isFirstArcade(level: Level, mode: Mode): Boolean =
        previewRedesign && mode == Mode.ADVENTURE && level.index == 0 && level.sourceSha256 == ArenaBrickArt.STAGE_SHA

    private fun isDefaultWorker(fighter: Fighter): Boolean =
        fighter.character == "worker" && fighter.color == 0

    private fun authoredStageStrip(name: String, path: String, density: Int = 6): Anim? {
        val m = meta.getJSONObject(name)
        val strip = SpriteStrip(m.getInt("w"), m.getInt("h"), m.getInt("frames"))
        val bmp = hdStrip("anim/hd/arcade01/$path.png", strip, density) ?: return null
        return Anim(bmp, strip.width, strip.height, strip.frames, m.getInt("ax"), m.getInt("ay"))
    }

    private val stageOneBonusSprites = setOf("bonus_bomb", "bonus_fire_normal", "bonus_speed",
        "bonus_life", "bonus_fire", "bomb_cross", "bomb_kick", "bonus_random")

    internal fun usesFaithfulStageOne(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 0 &&
            level.sourceSha256 == ArenaBrickArt.STAGE_SHA

    // Stage 2 shares the original identities of classic Adventure actors and
    // objects, not Stage 1's scenery or any experimental redesign.
    internal fun usesFaithfulStageTwo(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 1 &&
            level.sourceSha256 == ArenaBrickArt.STAGE02_SHA

    private fun usesFaithfulMeadow(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 3 &&
            level.sourceSha256 == ArenaBrickArt.STAGE04_SHA

    private val meadowDust by lazy {
        val strip = SpriteStrip(12, 8, 1)
        hdStrip("levels/hd/lvl003/foot-dust.png", strip, 8)?.let {
            Anim(it, 12, 8, 1, 6, 4)
        }
    }

    internal fun stageFootDust(level: Level, mode: Mode): Anim? =
        if ((level.index in 0..5 || mode == Mode.BATTLE) && usesFaithfulArcadeArt(level, mode)) meadowDust else null

    private fun usesFaithfulSlateHalls(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 4 &&
            level.sourceSha256 == ArenaBrickArt.STAGE05_SHA

    private fun usesFaithfulTerracottaMaze(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 5 &&
            level.sourceSha256 == ArenaBrickArt.STAGE06_SHA

    private fun usesFaithfulOrchard(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 6 &&
            level.sourceSha256 == ArenaBrickArt.STAGE07_SHA

    private fun usesFaithfulGrassKeep(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE &&
            ((level.index == 7 && level.sourceSha256 == ArenaBrickArt.STAGE08_SHA) ||
                (level.index == 8 && level.sourceSha256 == ArenaBrickArt.STAGE09_SHA) ||
                (level.index == 9 && level.sourceSha256 == ArenaBrickArt.STAGE10_SHA))

    private fun usesFaithfulSteelWorks(level: Level, mode: Mode) =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 11 &&
            level.sourceSha256 == ArenaBrickArt.STAGE12_SHA

    private fun usesFaithfulSteelCourt(level: Level, mode: Mode): Boolean =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 10 &&
            level.sourceSha256 == ArenaBrickArt.STAGE11_SHA

    private fun usesFaithfulPipeWorks(level: Level, mode: Mode) =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 12 &&
            level.sourceSha256 == ArenaBrickArt.STAGE13_SHA

    private fun usesFaithfulManifold(level: Level, mode: Mode) =
        !previewRedesign && mode == Mode.ADVENTURE && level.index == 13 &&
            level.sourceSha256 == ArenaBrickArt.STAGE14_SHA

    internal fun usesFaithfulLaterArcade(level: Level, mode: Mode): Boolean =
        usesFaithfulStageTwo(level, mode) || (!previewRedesign && mode == Mode.ADVENTURE &&
            level.index == 2 && level.sourceSha256 == ArenaBrickArt.STAGE03_SHA) ||
            usesFaithfulMeadow(level, mode) || usesFaithfulSlateHalls(level, mode) ||
            usesFaithfulTerracottaMaze(level, mode) || usesFaithfulOrchard(level, mode) ||
            usesFaithfulGrassKeep(level, mode) || usesFaithfulSteelCourt(level, mode) || usesFaithfulSteelWorks(level, mode) ||
            usesFaithfulPipeWorks(level, mode) || usesFaithfulManifold(level, mode) ||
            (!previewRedesign && mode == Mode.ADVENTURE && ArenaBrickArt.isLateAdventure(level))

    internal fun usesFaithfulArcadeArt(level: Level, mode: Mode) =
        usesFaithfulStageOne(level, mode) || usesFaithfulLaterArcade(level, mode) ||
            (!previewRedesign && mode == Mode.BATTLE && ArenaBrickArt.isBattle(level))

    private val paintedStageTwoAlien by lazy {
        val name = "enemy_7"
        val m = meta.getJSONObject(name)
        val strip = SpriteStrip(m.getInt("w"), m.getInt("h"), m.getInt("frames"))
        hdStrip("anim/hd/arcade02/enemy_7-variant3.png", strip, 4)?.let {
            Anim(it, strip.width, strip.height, strip.frames, m.getInt("ax"), m.getInt("ay"))
        }
    }

    // Keep the large runner's own 32x36 frame box and pivot, even when its
    // direction table shares timing with the smaller alien.
    private val paintedLargeRunner by lazy {
        val m = meta.getJSONObject("enemy_8")
        val strip = SpriteStrip(m.getInt("w"), m.getInt("h"), m.getInt("frames"))
        hdStrip("anim/hd/arcade15/enemy_8-variant3.png", strip, 4)?.let {
            Anim(it, strip.width, strip.height, strip.frames, m.getInt("ax"), m.getInt("ay"))
        }
    }

    private fun meadowEnemy(name: String): Anim? {
        val m = meta.getJSONObject(name)
        val strip = SpriteStrip(m.getInt("w"), m.getInt("h"), m.getInt("frames"))
        return hdStrip("anim/hd/arcade04/$name-variant1.png", strip, 8)?.let {
            Anim(it, strip.width, strip.height, strip.frames, m.getInt("ax"), m.getInt("ay"))
        }
    }

    private val paintedMeadowWorm by lazy { meadowEnemy("enemy_5") }
    private val paintedMeadowBeetle by lazy { meadowEnemy("enemy_10") }

    // The stage's authored icon language is atomic. If an atlas is missing
    // or has the wrong frame contract, leave the whole family stock.
    private val faithfulStageOnePickups by lazy {
        val icons = LinkedHashMap<String, Anim>()
        for (name in stageOneBonusSprites + setOf("key", "bomb")) {
            val art = authoredStageStrip(name, "faithful-pickups/$name", density = 8)
            if (art == null) {
                icons.values.forEach { it.bitmap.recycle() }
                return@lazy emptyMap()
            }
            icons[name] = art
        }
        icons
    }

    internal fun stageKey(level: Level, mode: Mode): Anim =
        if (usesFaithfulArcadeArt(level, mode))
            faithfulStageOnePickups["key"] ?: anim("key")
        else stageAnim(level, "key")

    // Separate effect identities even where the legacy sheets use the same
    // random glyph. Keep the deployed sprite and the inventory badge distinct.
    private val arenaSymbols by lazy {
        val sheet = hdStrip("anim/hd/arena-symbols.png",SpriteStrip(16,32,16),8)
            ?: return@lazy emptyMap<String,Anim>()
        val symbols = mutableMapOf<String,Anim>()
        fun take(key:String, column:Int, row:Int, frames:Int) {
            val crop = Bitmap.createBitmap(sheet, column*128,row*128,frames*128,128)
            symbols[key] = Anim(crop,16,16,frames,8,8)
        }
        for (record in 0..12) {
            val key = requireNotNull(Original.bonusType(record))
            take(key,record,0,if (record == 12) 4 else 1)
        }
        take("placed",0,1,8)
        take("linked",8,1,8)
        sheet.recycle()
        symbols
    }

    internal fun pickup(level: Level, mode: Mode, type: String): Anim {
        if (usesFaithfulArcadeArt(level,mode)) arenaSymbols[type]?.let { return it }
        val legacy = when (type) {
            "fire" -> "bonus_fire_normal"
            "bomb" -> "bonus_bomb"
            "remote" -> "bomb_cross"
            "kick" -> "bomb_kick"
            "speed" -> "bonus_speed"
            "superfire" -> "bonus_fire"
            "life" -> "bonus_life"
            else -> "bonus_random"
        }
        return stageBonus(level,mode,legacy)
    }

    internal fun stageNormalBomb(level: Level, mode: Mode): Anim =
        if (usesFaithfulArcadeArt(level, mode))
            arenaSymbols["placed"] ?: faithfulStageOnePickups["bomb"] ?: anim("bomb")
        else anim("bomb")

    // Remote and kick share filenames with live bombs in stock. Give their
    // collectibles a separate cache key so reskinning never changes a live bomb.
    internal fun stageBonus(level: Level, mode: Mode, name: String): Anim {
        if (usesFaithfulArcadeArt(level, mode) && name in stageOneBonusSprites)
            return faithfulStageOnePickups[name] ?: anim(name)
        if (!isFirstArcade(level, mode) || name !in stageOneBonusSprites) return anim(name)
        return cache.getOrPut("arcade01:pickup:$name") {
            authoredStageStrip(name, "pickups/$name") ?: anim(name)
        }
    }

    // These are deployed sprites, distinct from the two collectible strips
    // that share the same legacy names. Use the matched pair or stock pair.
    private val faithfulSpecialBombs by lazy {
        val remote = authoredStageStrip("bomb_cross", "faithful-special/bomb_cross", density = 8)
        val kicked = authoredStageStrip("bomb_kick", "faithful-special/bomb_kick", density = 8)
        if (remote != null && kicked != null) mapOf("bomb_cross" to remote, "bomb_kick" to kicked)
        else {
            remote?.bitmap?.recycle()
            kicked?.bitmap?.recycle()
            emptyMap()
        }
    }

    internal fun stagePlacedBomb(level: Level, mode: Mode, name: String): Anim {
        if (usesFaithfulArcadeArt(level, mode) && (name == "bomb_cross" || name == "bomb_kick"))
            return arenaSymbols[if (name == "bomb_cross") "linked" else "placed"]
                ?: faithfulSpecialBombs[name] ?: anim(name)
        if (!isFirstArcade(level, mode) || (name != "bomb_cross" && name != "bomb_kick")) return anim(name)
        return cache.getOrPut("arcade01:deployed:$name") {
            authoredStageStrip(name, "deployed/$name") ?: anim(name)
        }
    }

    private val stageOneCrawlerPuff by lazy { authoredStageStrip("puff", "deployed/crawler_puff") }

    private val faithfulStageOneRespawn by lazy {
        authoredStageStrip("respawn", "faithful-effects/respawn", density = 4)
    }

    internal fun stageRespawn(level: Level, mode: Mode): Anim =
        if (usesFaithfulArcadeArt(level, mode)) faithfulStageOneRespawn ?: anim("respawn")
        else anim("respawn")

    private val faithfulBrickDust by lazy { authoredStageStrip("brick_smoke", "faithful-effects/brick_smoke", density = 6) }

    // Appearance only: retain the same verified movement clips and existing
    // type-4 defeat cue. Missing either strip makes this pair fall back together.
    private val faithfulCrawler by lazy {
        val body = authoredStageStrip("enemy_4", "faithful-effects/crawler", density = 8)
        val puff = authoredStageStrip("puff", "faithful-effects/puff", density = 8)
        if (body != null && puff != null) mapOf("body" to body, "puff" to puff)
        else {
            body?.bitmap?.recycle()
            puff?.bitmap?.recycle()
            emptyMap()
        }
    }

    private fun isStageCrawler(alien: Alien) = alien.creatureType == 4 && alien.creatureVariant == 1

    internal fun stageCreaturePuff(level: Level, mode: Mode, alien: Alien): Anim {
        if (usesFaithfulArcadeArt(level, mode) && isStageCrawler(alien))
            faithfulCrawler["puff"]?.let { return it }
        if (isFirstArcade(level, mode) && alien.creatureType == 4 && alien.creatureVariant == 1) {
            stageOneCrawlerPuff?.let { return it }
        }
        return anim("puff")
    }

    private val stageOneCrawler by lazy { authoredStageStrip("enemy_4", "actors/enemy_4") }
    private val stageOneWorkerDeath by lazy { authoredStageStrip("death", "worker/death") }

    // Both characters originally use the same knockout resource and palette.
    // Share that bitmap, while keeping each character's full pack atomic.
    private val faithfulKnockout by lazy { authoredStageStrip("death", "faithful-worker/death", density = 8) }

    private fun loadFaithfulActor(folder: String, idle: String, move: String): Map<String, Anim> {
        val death = faithfulKnockout ?: return emptyMap()
        val standing = authoredStageStrip(idle, "$folder/$idle", density = 8) ?: return emptyMap()
        val walking = authoredStageStrip(move, "$folder/$move", density = 8)
        if (walking == null) {
            standing.bitmap.recycle()
            return emptyMap()
        }
        return mapOf(idle to standing, move to walking, "death" to death)
    }

    private val faithfulWorker by lazy { loadFaithfulActor("faithful-worker", "worker", "original_1") }
    private val faithfulSkater by lazy { loadFaithfulActor("faithful-skater", "skater", "original_18") }

    // The girl has four distinct directional strips and a unique KO atlas.
    // Fall back as one family if an individual strip fails validation.
    private fun loadFaithfulDirectionalHero(folder: String, ids: List<String>): Map<String, Anim> {
        val pack = linkedMapOf<String, Anim>()
        for (id in ids) {
            val art = authoredStageStrip(id, "$folder/$id", density = 8)
            if (art == null) {
                pack.values.forEach { it.bitmap.recycle() }
                return emptyMap()
            }
            pack[id] = art
        }
        return pack
    }

    private val faithfulGirl by lazy {
        loadFaithfulDirectionalHero("faithful-girl", listOf("girl", "original_6", "original_7", "original_8", "original_9", "original_10"))
    }
    private val faithfulFatman by lazy {
        loadFaithfulDirectionalHero("faithful-fatman", listOf("fatman", "original_12", "original_13", "original_14", "original_15", "original_16"))
    }

    private val outfits = android.util.LruCache<String, Map<String, Anim>>(4)

    private fun recolorPaint(name: String, art: Anim, color: Int): Anim? {
        val density = 8
        val indexWidth = art.w * art.frames
        val indexHeight = art.h
        val path = "anim/${name}_idx.png"
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
            am.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outMimeType != "image/png" || bounds.outWidth != indexWidth ||
                bounds.outHeight != indexHeight) return null
            val idx = am.open(path).use { BitmapFactory.decodeStream(it, null,
                BitmapFactory.Options().apply { inScaled = false; inPremultiplied = false }) } ?: return null
            val indices = IntArray(indexWidth*indexHeight)
            try { idx.getPixels(indices,0,indexWidth,0,0,indexWidth,indexHeight) }
            finally { idx.recycle() }
            val src = art.bitmap
            val px = IntArray(src.width*src.height)
            src.getPixels(px,0,src.width,0,0,src.width,src.height)
            PaintedCostume.apply(px,indices,art.w,art.h,art.frames,density,playerPalettes[0],playerPalettes[color])
            val bmp = Bitmap.createBitmap(px,src.width,src.height,Bitmap.Config.ARGB_8888)
            Anim(bmp,art.w,art.h,art.frames,art.ax,art.ay)
        } catch (_: java.io.IOException) { null }
    }

    private fun faithfulPlayerArt(level: Level, mode: Mode, fighter: Fighter, asset: String): Anim? {
        if (!usesFaithfulArcadeArt(level, mode) || fighter.color !in playerPalettes.indices) return null
        val base = when (fighter.character) {
            "worker" -> faithfulWorker
            "skater" -> faithfulSkater
            "girl" -> faithfulGirl
            "fatman" -> faithfulFatman
            else -> return null
        }
        if (fighter.color == 0) return base[asset]
        if (asset !in base) return null
        val key = "${fighter.character}:${fighter.color}"
        var outfit = outfits.get(key)
        if (outfit == null) {
            val built = linkedMapOf<String, Anim>()
            for ((name, art) in base) {
                val colored = recolorPaint(name,art,fighter.color)
                if (colored == null) {
                    built.values.forEach { it.bitmap.recycle() }
                    built.clear()
                    break
                }
                built[name] = colored
            }
            outfits.put(key, built)
            outfit = built
        }
        return outfit[asset]
    }

    private fun armoredCreature(id: String, name: String, density: Int): Anim? {
        val m = meta.getJSONObject(id)
        val strip = SpriteStrip(m.getInt("w"),m.getInt("h"),m.getInt("frames"))
        val art = hdStrip("anim/hd/cast/$name.png",strip,density) ?: return null
        art.prepareToDraw()
        return Anim(art,strip.width,strip.height,strip.frames,m.getInt("ax"),m.getInt("ay"))
    }
    private val predator by lazy { armoredCreature("enemy_7","predator",5) }
    private val brute by lazy { armoredCreature("enemy_8","brute",4) }

    internal fun stageEnemyMovement(level: Level, mode: Mode, alien: Alien, asset: String): Anim {
        if (alien.creatureVariant == 3 && usesFaithfulArcadeArt(level,mode)) {
            when (alien.creatureType) {
                6,7,9 -> if (asset == "enemy_6" || asset == "enemy_7" || asset == "enemy_9")
                    predator?.let { return it }
                8 -> if (asset == "enemy_8") brute?.let { return it }
            }
        }
        val meadow = usesFaithfulMeadow(level, mode)
        val slate = usesFaithfulSlateHalls(level, mode)
        val grassKeep = usesFaithfulGrassKeep(level, mode)
        val steelCourt = usesFaithfulSteelCourt(level, mode)
        fun stockAtlas(name: String) = OriginalCharacterMotion.enemyAtlas(name) { "$it.png" in animationFiles }
        if ((meadow || usesFaithfulOrchard(level, mode) || grassKeep || steelCourt) && asset == "enemy_5" &&
            alien.creatureType == 5 && alien.creatureVariant == 1 && stockAtlas(asset) == "worm")
            paintedMeadowWorm?.let { return it }
        if ((meadow || steelCourt) && asset == "enemy_10" && alien.creatureType == 10 &&
            alien.creatureVariant == 1 && stockAtlas(asset) == "beetle")
            paintedMeadowBeetle?.let { return it }
        // The port uses the same stock beetle PNG for these species; each
        // still advances its own original direction, frame and timing table.
        if (slate && asset == "enemy_11" && alien.creatureType == 11 && alien.creatureVariant == 1 &&
            stockAtlas("enemy_11") == "beetle" && stockAtlas("enemy_10") == "beetle")
            paintedMeadowBeetle?.let { return it }
        val lateArcade = !previewRedesign && mode == Mode.ADVENTURE && ArenaBrickArt.isLateAdventure(level)
        if (lateArcade && asset == "enemy_8" && alien.creatureType == 8 &&
            alien.creatureVariant == 3 && stockAtlas(asset) == "alien_big")
            paintedLargeRunner?.let { return it }
        if ((meadow || slate || usesFaithfulTerracottaMaze(level, mode) || lateArcade) &&
            asset == "enemy_9" && alien.creatureType == 9 && alien.creatureVariant == 3 &&
            stockAtlas(asset) == "alien" && stockAtlas("enemy_7") == "alien")
            paintedStageTwoAlien?.let { return it }
        if ((grassKeep || usesFaithfulSteelWorks(level, mode) || usesFaithfulPipeWorks(level, mode) ||
            usesFaithfulManifold(level, mode)) && asset == "enemy_6" && alien.creatureType == 6 && alien.creatureVariant == 3 &&
            stockAtlas(asset) == "alien" && stockAtlas("enemy_7") == "alien")
            paintedStageTwoAlien?.let { return it }
        if (usesFaithfulLaterArcade(level, mode) && asset == "enemy_7" &&
            alien.creatureType == 7 && alien.creatureVariant == 3) {
            paintedStageTwoAlien?.let { return it }
        }
        if (usesFaithfulArcadeArt(level, mode) && isStageCrawler(alien) && asset == "enemy_4")
            faithfulCrawler["body"]?.let { return it }
        if (isFirstArcade(level, mode) && alien.creatureType == 4 && alien.creatureVariant == 1 && asset == "enemy_4") {
            stageOneCrawler?.let { return it }
        }
        return enemyAnim(asset)
    }

    // Canonical rows are idle and walk. Derive directed strips from the same
    // clip table the game uses so a different order in the original records
    // never swaps left, right, front or back.
    private val castPacks = android.util.LruCache<Int,Map<String,Anim>>(5)
    private fun castMovement(f: Fighter, asset: String): Anim? {
        val actor = when(f.character) {
            "worker" -> 0
            "girl" -> 1
            "fatman" -> 2
            "skater" -> 3
            else -> return null
        }
        val key = actor*playerPalettes.size+f.color
        castPacks.get(key)?.let { return it[asset] }
        val sheet = hdStrip("anim/hd/cast/${f.character}.png",SpriteStrip(16,48,32),8)
        if (sheet == null) {
            castPacks.put(key,emptyMap())
            return null
        }
        val pack = HashMap<String,Anim>()
        try {
            fun extract(id: String, offset: Int, row: Int, frames: Int) {
                val w = frames*128
                val pixels = IntArray(w*192)
                sheet.getPixels(pixels,0,w,offset*128,row*192,w,192)
                if (f.color != 0) PaintedCostume.cast(pixels,playerPalettes[f.color])
                val image = Bitmap.createBitmap(pixels,w,192,Bitmap.Config.ARGB_8888)
                image.prepareToDraw()
                pack[id] = Anim(image,16,24,frames,8,12)
            }
            extract(f.character,0,0,32)
            for (dir in 0..3) {
                val id = OriginalCharacterMotion.movement(f.character,dir,true).asset
                if (id in pack) continue
                val frames = meta.getJSONObject(id).getInt("frames")
                val offset = if (frames == 32) 0 else
                    OriginalCharacterMotion.movement(f.character,dir,false).frames.first()/8*8
                extract(id,offset,1,frames)
            }
        } finally { sheet.recycle() }
        castPacks.put(key,pack)
        return pack[asset]
    }

    internal fun fighterMovement(level: Level, mode: Mode, fighter: Fighter, asset: String): Anim {
        if (usesFaithfulArcadeArt(level,mode) && fighter.color in playerPalettes.indices)
            castMovement(fighter,asset)?.let { return it }
        faithfulPlayerArt(level, mode, fighter, asset)?.let { return it }
        if (isFirstArcade(level, mode) && isDefaultWorker(fighter) && (asset == "worker" || asset == "original_1")) {
            stageOneWorkerMotion[asset]?.let { return it }
        }
        return tinted(asset, fighter.color)
    }

    internal fun fighterDeath(level: Level, mode: Mode, fighter: Fighter, asset: String): Anim {
        faithfulPlayerArt(level, mode, fighter, asset)?.let { return it }
        if (isFirstArcade(level, mode) && isDefaultWorker(fighter) && asset == "death" && stageOneWorkerMotion.isNotEmpty()) {
            stageOneWorkerDeath?.let { return it }
        }
        return tinted(asset, fighter.color)
    }

    fun character(ch: String, color: Int) = tinted(ch, color)

    internal val stageStatusStickCap by lazy {
        hdStrip("hud/faithful01/stick-cap.png", SpriteStrip(32, 32, 1), 8)
    }

    // Frame zero is the same standing pose used by the original status portrait.
    // Use the same painted costume in the HUD as on the arena floor.
    internal fun stageStatusPortrait(g: Game): Anim {
        val hero = g.human
        return faithfulPlayerArt(g.level, g.mode, hero, hero.character)
            ?: character(hero.character, hero.color)
    }
    /** Qualunque sprite a indici (bandiere, basi…) colorato con una palette giocatore. */
    fun tintedAnim(name: String, color: Int) = tinted(name, color)
    /** Illustrazione grande del personaggio (menu originale), nel colore scelto. */
    fun art(ch: String, color: Int) = tinted("art_$ch", color)
    private val heroArt6x by lazy {
        val result = linkedMapOf<String,Anim>()
        for (name in listOf("worker","girl","fatman","skater")) {
            val m=meta.getJSONObject("art_$name")
            val strip=SpriteStrip(m.getInt("w"),m.getInt("h"),m.getInt("frames"))
            val bmp=hdStrip("menu/hero-hd/$name.png",strip,6)
            if(bmp==null) {
                result.values.forEach{it.bitmap.recycle()}
                return@lazy emptyMap()
            }
            result[name]=Anim(bmp,strip.width,strip.height,strip.frames,m.getInt("ax"),m.getInt("ay"))
        }
        result
    }
    private val tintedHeroArt=android.util.LruCache<String,Anim>(8)
    internal fun selectionPortrait(ch: String, color: Int): Anim {
        val original=heroArt6x[ch] ?: return art(ch,color)
        if(color==0) return original
        val key="$ch:$color"
        tintedHeroArt.get(key)?.let { return it }
        val src=original.bitmap
        val px=IntArray(src.width*src.height)
        src.getPixels(px,0,src.width,0,0,src.width,src.height)
        val pal=playerPalettes[color]
        for(i in px.indices) px[i]=HeroMenuPalette.tint(px[i],pal)
        val bitmap=Bitmap.createBitmap(px,src.width,src.height,Bitmap.Config.ARGB_8888)
        return Anim(bitmap,original.w,original.h,original.frames,original.ax,original.ay)
            .also{tintedHeroArt.put(key,it)}
    }
    fun death(color: Int) = tinted("death", color)

    fun level(i: Int) = Level.load(am, i, previewRedesign)
    internal fun arenaLighting(level: Level, mode: Mode, authoredBackdrop: Boolean): ArenaLighting? {
        if (previewRedesign || (mode != Mode.ADVENTURE && !ArenaBrickArt.isBattle(level))) return null
        val stageOne = level.index == 0 && level.sourceSha256 == ArenaBrickArt.STAGE_SHA
        val laterStage = (authoredBackdrop && usesFaithfulArcadeArt(level, mode)) ||
            ArenaBrickArt.isLateAdventure(level)
        val manifold = usesFaithfulManifold(level, mode)
        return if (stageOne || laterStage) ArenaLighting(level,
            usesFaithfulSteelWorks(level, mode) || usesFaithfulPipeWorks(level, mode) || manifold,
            directionalActors = stageOne || laterStage,
            foundry = authoredBackdrop && ArenaBrickArt.isLateAdventure(level)) else null
    }
    internal fun backdrop(level: Level) = ArenaBackdrop.load(am, level, tiles)

    // ---------------- audio ----------------
    private val maxEffectStreams = 8
    private val pool = SoundPool.Builder().setMaxStreams(maxEffectStreams)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val sfx = HashMap<String, Int>()
    private val effects = ForegroundSoundEffects(
        { id, gain, priority -> pool.play(id, gain, gain, priority, 0, 1f) },
        pool::stop,
        pool::autoPause,
        pool::release,
    )

    init {
        for (f in am.list("sounds") ?: emptyArray()) {
            try {
                sfx[f.removeSuffix(".wav")] = am.openFd("sounds/$f").use { pool.load(it, 1) }
            } catch (e: Exception) {
                Log.e("ExplodeArena", "suono non caricato: $f", e)
            }
        }
    }

    fun play(name: String, volume: Float = 1f, priority: Int = SoundCuePriority.forEffect(name)) {
        val id = sfx[name] ?: return
        effects.play(id, volume, priority)
    }

    fun setEffectsForeground(active: Boolean) = effects.setForeground(active)

    // ---------------- musica ----------------
    // PCM del mixer ARM originale; AAC-LC e Ogg come fallback.
    // Tutte le operazioni sul lettore sono serializzate sullo stesso Looper.
    private val audioThread = android.os.HandlerThread("explode-audio").apply { start() }
    private val audio = android.os.Handler(audioThread.looper)
    private val cacheDir = context.cacheDir
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val musicAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var music: MediaPlayer? = null
    private var currentTrack = ""
    @Volatile private var wantedTrack = "menu"
    @Volatile private var loopWanted = true
    private var jingle: MediaPlayer? = null
    @Volatile private var paused = true
    @Volatile private var released = false
    private val focus = MusicFocus()
    private val resultCue = ResultMusicCue()
    private var abandonPlatformFocus: (() -> Unit)? = null

    private fun mayPlayMusic() = !released && !paused && musicOn
    @Volatile var musicOn = true
        set(v) {
            field = v
            if (!released) audio.post {
                if (!musicOn) { resultCue.clear(); stopMusicNow(); stopJingleNow(); abandonFocus() }
                else syncMusic()
            }
        }

    /** Seleziona il brano senza riattivare l'audio durante una pausa dell'Activity. */
    fun playMusic(track: String) {
        wantedTrack = track
        loopWanted = true
        if (!released) audio.post { syncMusic() }
    }

    private fun syncMusic() {
        if (!loopWanted) return
        resultCue.clear()
        if (!mayPlayMusic() || !requestFocus()) return
        val track = wantedTrack
        val mp = music
        if (mp != null && currentTrack == track) {
            if (isPlaying(mp)) return
            try { mp.start(); return } catch (_: IllegalStateException) { /* reopen below */ }
        }
        stopJingleNow()
        stopMusicNow()
        music = openTrack(track, true)
        currentTrack = if (music != null) track else ""
        if (music == null) abandonFocus()
    }

    fun startMusic(resumeTrack: Boolean = true) {
        if (released) return
        loopWanted = resumeTrack
        paused = false
        if (resumeTrack) audio.post { syncMusic() }
    }

    /** Jingle breve: non riavvia la musica del livello al termine. */
    fun playJingle(name: String) {
        if (released) return
        loopWanted = false
        audio.post {
            if (loopWanted) return@post // a newer scene superseded the result
            stopMusicNow(); stopJingleNow()
            resultCue.clear()
            if (!mayPlayMusic()) return@post
            resultCue.enqueue(name)
            syncResultMusic()
        }
    }

    private fun syncResultMusic() {
        if (loopWanted || !mayPlayMusic()) {
            resultCue.clear()
            return
        }
        val granted = requestFocus()
        val name = resultCue.consume(granted, focus.temporarilyInterrupted)
        if (name == null) {
            if (!focus.temporarilyInterrupted) abandonFocus()
            return
        }
        jingle = openTrack(name, false)
        if (jingle == null) abandonFocus()
    }

    private fun playbackSpeed(mp: MediaPlayer) = try { mp.playbackParams.speed.toString() } catch (e: Exception) { "unknown" }

    private fun isPlaying(mp: MediaPlayer) = try { mp.isPlaying } catch (e: IllegalStateException) { false }

    @Suppress("DEPRECATION")
    private fun requestFocus(): Boolean = focus.acquire { token ->
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            audio.post { onFocusChange(token, change) }
        }
        try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(musicAttributes)
                    .setOnAudioFocusChangeListener(listener, audio)
                    .setWillPauseWhenDucked(true)
                    .build()
                audioManager.requestAudioFocus(request).also {
                    if (it == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                        abandonPlatformFocus = { audioManager.abandonAudioFocusRequest(request) }
                    }
                }
            } else {
                audioManager.requestAudioFocus(listener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN).also {
                    if (it == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                        abandonPlatformFocus = { audioManager.abandonAudioFocus(listener) }
                    }
                }
            }
            result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (e: Exception) {
            Log.w("ExplodeArena", "Could not acquire music focus", e)
            false
        }
    }

    private fun onFocusChange(token: Long, change: Int) {
        val signal = when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> MusicFocus.Signal.GAIN
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                MusicFocus.Signal.TEMPORARY_LOSS
            AudioManager.AUDIOFOCUS_LOSS -> MusicFocus.Signal.PERMANENT_LOSS
            else -> return
        }
        when (focus.receive(token, signal)) {
            MusicFocus.Action.NONE -> Unit
            MusicFocus.Action.PAUSE -> {
                try { music?.let { if (isPlaying(it)) it.pause() } }
                catch (_: IllegalStateException) { stopMusicNow() }
                try { jingle?.let { if (isPlaying(it)) it.pause() } }
                catch (_: IllegalStateException) { stopJingleNow() }
            }
            MusicFocus.Action.STOP -> {
                resultCue.clear()
                stopMusicNow(); stopJingleNow(); abandonFocus()
            }
            MusicFocus.Action.RESUME -> if (mayPlayMusic()) {
                if (loopWanted) syncMusic() else {
                    val mp = jingle
                    if (mp != null) {
                        try { if (!isPlaying(mp)) mp.start() }
                        catch (_: IllegalStateException) { stopJingleNow(); abandonFocus() }
                    } else syncResultMusic()
                }
            }
        }
    }

    private fun abandonFocus() {
        focus.clear()
        val releaseFocus = abandonPlatformFocus
        abandonPlatformFocus = null
        try { releaseFocus?.invoke() } catch (e: Exception) {
            Log.w("ExplodeArena", "Could not release music focus", e)
        }
    }

    private fun openTrack(track: String, loop: Boolean): MediaPlayer? {
        for (ext in listOf("wav", "m4a", "ogg")) {
            val path = "music/$track.$ext"
            // Se l'asset nel pacchetto è compresso o il lettore non accetta offset/length,
            // prova anche un file fisico nella cache privata (nessun permesso storage).
            open(path, loop, false)?.let { return it }
            open(path, loop, true)?.let { return it }
        }
        Log.e("ExplodeArena", "nessun formato riproducibile per $track")
        return null
    }

    private fun open(path: String, loop: Boolean, useCache: Boolean): MediaPlayer? {
        var player: MediaPlayer? = null
        return try {
            val mp = MediaPlayer()
            player = mp
            mp.setAudioAttributes(musicAttributes)
            if (useCache) {
                val file = java.io.File(cacheDir, "ea_v015_" + path.substringAfterLast('/'))
                am.open(path).use { input -> file.outputStream().use { input.copyTo(it) } }
                mp.setDataSource(file.absolutePath)
            } else {
                am.openFd(path).use { fd ->
                    mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
            }
            mp.prepare()
            mp.isLooping = loop
            mp.setVolume(1f, 1f)
            mp.setOnErrorListener { p, what, extra ->
                Log.e("ExplodeArena", "errore musica $path ($what/$extra)")
                // Callback sullo stesso Looper. Non riavviare ricorsivamente un asset guasto.
                if (music === p) { music = null; currentTrack = ""; p.release(); abandonFocus() }
                else if (jingle === p) { jingle = null; p.release(); abandonFocus() }
                true
            }
            if (!loop) mp.setOnCompletionListener { p ->
                if (jingle === p) { jingle = null; p.release(); abandonFocus() }
            }
            if (!mayPlayMusic() || !focus.granted || loop != loopWanted) { mp.release(); return null }
            // La velocità deve essere indipendente dal clock della simulazione.
            // Nessuna correzione arbitraria del tempo del modulo originale.
            try { mp.playbackParams = mp.playbackParams.setSpeed(1.0f).setPitch(1.0f) }
            catch (e: Exception) { Log.w("ExplodeArena", "default playback speed retained", e) }
            mp.start()
            Log.i("ExplodeArena", "musica avviata: $path cache=$useCache duration=${mp.duration}ms playing=${mp.isPlaying} speed=${playbackSpeed(mp)}")
            if (loop) audio.postDelayed({
                if (music === mp) {
                    try { Log.i("ExplodeArena", "music check: $path pos=${mp.currentPosition}ms playing=${mp.isPlaying} speed=${playbackSpeed(mp)}") }
                    catch (e: IllegalStateException) { Log.w("ExplodeArena", "music check failed", e) }
                }
            }, 1500L)
            mp
        } catch (e: Exception) {
            player?.release()
            Log.e("ExplodeArena", "musica non avviata: $path cache=$useCache", e)
            null
        }
    }

    private fun stopJingleNow() { jingle?.release(); jingle = null }

    private fun stopMusicNow() {
        music?.release()
        music = null
        currentTrack = ""
    }

    fun pauseMusic() {
        paused = true
        if (!released) audio.post {
            try { music?.let { if (isPlaying(it)) it.pause() } } catch (_: IllegalStateException) { stopMusicNow() }
            resultCue.clear()
            stopJingleNow(); abandonFocus()
        }
    }

    fun stopMusic() = audio.post { stopMusicNow() }
    fun stopJingle() = audio.post { resultCue.clear(); stopJingleNow() }

    fun release() {
        if (released) return
        released = true; paused = true
        effects.release()
        audio.post { resultCue.clear(); stopMusicNow(); stopJingleNow(); abandonFocus(); audioThread.quitSafely() }
    }
}
