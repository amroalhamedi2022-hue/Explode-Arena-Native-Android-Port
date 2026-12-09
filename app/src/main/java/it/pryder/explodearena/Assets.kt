package it.pryder.explodearena

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log
import org.json.JSONObject

/** Animazione originale: striscia orizzontale di frame + punto di ancoraggio. */
class Anim(val bitmap: Bitmap, val w: Int, val h: Int, val frames: Int, val ax: Int, val ay: Int) {
    private val src = Rect()
    private val dst = Rect()

    /** Disegna il frame con l'ancoraggio sul punto (x, y) del livello. */
    fun draw(c: Canvas, frame: Int, x: Float, y: Float, paint: Paint) {
        val f = ((frame % frames) + frames) % frames
        src.set(f * w, 0, f * w + w, h)
        val left = (x - ax).toInt()
        val top = (y - ay).toInt()
        dst.set(left, top, left + w, top + h)
        c.drawBitmap(bitmap, src, dst, paint)
    }

    /** Disegna il frame scalato dentro un rettangolo dello schermo (per i menu). */
    fun drawIn(c: Canvas, frame: Int, out: Rect, paint: Paint) {
        val f = ((frame % frames) + frames) % frames
        src.set(f * w, 0, f * w + w, h)
        c.drawBitmap(bitmap, src, out, paint)
    }
}

class Assets(context: Context) {
    private val am = context.assets
    private val meta = JSONObject(am.open("anim/meta.json").bufferedReader().use { it.readText() })
    private val cache = HashMap<String, Anim>()

    val tiles = TileSet(am, "tiles_arena.png")
    val menuTiles = TileSet(am, "tiles_menu.png")
    private val menuCache = HashMap<Int, MenuScreen>()
    fun menuScreen(i: Int): MenuScreen = menuCache.getOrPut(i) { MenuScreen(am, menuTiles, i) }
    val levelCount = Level.count(am)

    fun anim(name: String, metaKey: String = name): Anim = cache.getOrPut(name) {
        val m = meta.getJSONObject(metaKey)
        val bmp = am.open("anim/$name.png").use { BitmapFactory.decodeStream(it) }
        Anim(bmp, m.getInt("w"), m.getInt("h"), m.getInt("frames"), m.getInt("ax"), m.getInt("ay"))
    }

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

    fun character(ch: String, color: Int) = tinted(ch, color)
    /** Qualunque sprite a indici (bandiere, basi…) colorato con una palette giocatore. */
    fun tintedAnim(name: String, color: Int) = tinted(name, color)
    /** Illustrazione grande del personaggio (menu originale), nel colore scelto. */
    fun art(ch: String, color: Int) = tinted("art_$ch", color)
    fun death(color: Int) = tinted("death", color)

    fun level(i: Int) = Level.load(am, i)

    // ---------------- audio ----------------
    private val maxEffectStreams = 8
    private val pool = SoundPool.Builder().setMaxStreams(maxEffectStreams)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val sfx = HashMap<String, Int>()
    private val effects = ForegroundSoundEffects(
        maxEffectStreams,
        { id, gain -> pool.play(id, gain, gain, 1, 0, 1f) },
        pool::stop,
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

    fun play(name: String, volume: Float = 1f) {
        val id = sfx[name] ?: return
        effects.play(id, volume)
    }

    fun setEffectsForeground(active: Boolean) = effects.setForeground(active)

    // ---------------- musica ----------------
    // PCM del mixer ARM originale; AAC-LC e Ogg come fallback.
    // Tutte le operazioni sul lettore sono serializzate sullo stesso Looper.
    private val audioThread = android.os.HandlerThread("explode-audio").apply { start() }
    private val audio = android.os.Handler(audioThread.looper)
    private val cacheDir = context.cacheDir
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    private var music: MediaPlayer? = null
    private var currentTrack = ""
    @Volatile private var wantedTrack = "menu"
    private var jingle: MediaPlayer? = null
    @Volatile private var paused = true
    @Volatile private var released = false
    private val focusListener = android.media.AudioManager.OnAudioFocusChangeListener { change ->
        Log.d("ExplodeArena", "audio focus change: $change")
    }
    private var hasFocus = false

    @Volatile var musicOn = true
        set(v) {
            field = v
            if (!released) audio.post {
                if (!musicOn) { stopMusicNow(); stopJingleNow(); abandonFocus() }
                else syncMusic()
            }
        }

    /** Seleziona il brano senza riattivare l'audio durante una pausa dell'Activity. */
    fun playMusic(track: String) {
        wantedTrack = track
        if (!released) audio.post { syncMusic() }
    }

    private fun syncMusic() {
        if (released || !musicOn || paused) return
        val track = wantedTrack
        val mp = music
        if (mp != null && currentTrack == track) {
            if (isPlaying(mp)) return
            try { requestFocus(); mp.start(); return } catch (_: IllegalStateException) { /* reopen below */ }
        }
        stopJingleNow()
        stopMusicNow()
        requestFocus()
        music = openTrack(track, true)
        currentTrack = if (music != null) track else ""
    }

    fun startMusic(resumeTrack: Boolean = true) {
        if (released) return
        paused = false
        if (resumeTrack) audio.post { syncMusic() }
    }

    /** Jingle breve: non riavvia la musica del livello al termine. */
    fun playJingle(name: String) {
        if (released) return
        audio.post {
            stopMusicNow(); stopJingleNow()
            if (!musicOn || paused || released) return@post
            requestFocus()
            jingle = openTrack(name, false)
        }
    }

    private fun playbackSpeed(mp: MediaPlayer) = try { mp.playbackParams.speed.toString() } catch (e: Exception) { "unknown" }

    private fun isPlaying(mp: MediaPlayer) = try { mp.isPlaying } catch (e: IllegalStateException) { false }

    @Suppress("DEPRECATION")
    private fun requestFocus() {
        if (hasFocus) return
        try {
            val result = audioManager.requestAudioFocus(focusListener, android.media.AudioManager.STREAM_MUSIC,
                android.media.AudioManager.AUDIOFOCUS_GAIN)
            hasFocus = result == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            Log.i("ExplodeArena", "audio focus=$result")
        } catch (e: Exception) { Log.w("ExplodeArena", "focus audio non ottenuto", e) }
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        if (!hasFocus) return
        try { audioManager.abandonAudioFocus(focusListener) } catch (e: Exception) {
            Log.w("ExplodeArena", "rilascio audio focus", e)
        }
        hasFocus = false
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
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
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
                if (music === p) { music = null; currentTrack = ""; p.release() }
                else if (jingle === p) { jingle = null; p.release() }
                true
            }
            if (!loop) mp.setOnCompletionListener { p ->
                if (jingle === p) { jingle = null; p.release() }
            }
            if (paused || released || !musicOn) { mp.release(); return null }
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
            stopJingleNow(); abandonFocus()
        }
    }

    fun stopMusic() = audio.post { stopMusicNow() }
    fun stopJingle() = audio.post { stopJingleNow() }

    fun release() {
        if (released) return
        released = true; paused = true
        effects.release()
        audio.post { stopMusicNow(); stopJingleNow(); abandonFocus(); audioThread.quitSafely() }
    }
}
