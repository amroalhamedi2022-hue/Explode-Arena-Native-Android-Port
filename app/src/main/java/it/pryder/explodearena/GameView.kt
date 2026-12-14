package it.pryder.explodearena

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Choreographer
import android.view.MotionEvent
import android.os.Build
import java.util.concurrent.locks.LockSupport
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Schermate ricostruite sul menu originale:
 * splash Element Studio -> logo Infinite Dreams -> titolo/menu principale -> scelta eroe -> modalità -> partita.
 * I menu usano gli sfondi originali (menu.lvl000-020) disegnati a 176x208 e scalati.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private enum class Screen { SPLASH, MAIN, SELECT, MODES, OPTIONS, ARCADE_LEVELS, SETTINGS, CREDITS, HELP, PLAY }

    private class Button(val rect: RectF, val label: String, val color: Int, val action: () -> Unit)

    private val preferences = context.getSharedPreferences("native_game_v1", Context.MODE_PRIVATE)
    private var arenaLighting = preferences.getBoolean("arena_lighting", true)
    private val arcadeProgress = ArcadeProgress(ArenaCatalog.adventure.size, preferences.getInt("arcade_cleared", 0))
    private val assets = Assets(context).apply {
        musicOn = preferences.getBoolean("music_on", true)
    }
    private val aiSessionRandom = OriginalRandom.fromClock()
    private val lock = Any()
    private var hasTouchGesture = false
    private var inputWindowFocused = false

    private var screen = Screen.SPLASH
    private var transitionDirection = 0
    private var screenT = 0f          // secondi da quando la schermata è aperta
    private var mode = Mode.BATTLE
    private var multiplayerMenu = false
    private var mainSelection = 0
    private var modeSelection = 1
    private var heroColorFocus = false
    private var menuNotice = ""
    private var noticeUntil = 0f
    private var charIndex = preferences.getInt("hero", 0).coerceIn(0, CHARS.lastIndex)
    private var color = preferences.getInt("hero_color", 0).coerceIn(0, assets.playerPalettes.lastIndex.coerceAtLeast(0))
    private var levelIndex = 0
    private var game: Game? = null
    private var lastActionTap = Float.NEGATIVE_INFINITY
    private var t = 0f
    private var resultAnnounced = false
    private var campaignJustCompleted = false

    // opzioni multiplayer (menu originale: modalità, CPU, difficoltà, tempo, vittorie)
    private var optCtf = false
    private var optDomination = false
    private var optLms = false
    private var optLmsTime = 3
    private val series = RoundSeries()
    private var optDominationTime = 3
    private var optCpus = 3
    private var optDiff = 1
    private var optTime = 2
    private var optWins = 1
    private var optScore = 1
    private var optBonus = 1     // impostazione originale 0x6C: pochi / normali / molti
    private var optionFocus = 2
    private var optRegrow = 1    // impostazione originale 0x6B: ricrescita dei blocchi

    private val menuBomb = assets.menuAccent("menu_bomb")
    private val gameplayBomb by lazy { assets.anim("bomb") }
    private val arcadeHudArt by lazy { ArcadeHudArt.load(context.assets) }
    private var arcadeHudLayout: ArcadeHudLayout? = null
    private var arcadeRemoteHudLayout: ArcadeHudLayout? = null
    // font originali: grande dorato e piccolo bianco
    private val fontBig = OriginalBitmapText(context.assets, "menu_1", "bitmap_text/faithful-hd/menu_1.png")
    private val fontSmall = OriginalBitmapText(context.assets, "menu_0", "bitmap_text/faithful-hd/menu_0.png")
    private val fontPink = OriginalBitmapText(context.assets, "menu_1_pink", "bitmap_text/faithful-hd/menu_1_pink.png")
    private val fontCyan = OriginalBitmapText(context.assets, "menu_1_cyan", "bitmap_text/faithful-hd/menu_1_cyan.png")
    private val menuSpark = assets.menuAccent("menu_spark")
    private val darkArt = Paint().apply {
        isFilterBitmap = false
        val cm = ColorMatrix().apply { setSaturation(0f) }
        cm.postConcat(ColorMatrix(floatArrayOf(
            .26f,0f,0f,0f,0f, 0f,.26f,0f,0f,0f, 0f,0f,.26f,0f,0f, 0f,0f,0f,1f,0f)))
        colorFilter = ColorMatrixColorFilter(cm)
    }
    private val sparkPaint = Paint().apply {
        isFilterBitmap = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val hudBig = OriginalBitmapText(context.assets, "game_1")
    private val hudSmall = OriginalBitmapText(context.assets, "game_0")
    private val faithfulHudSmall by lazy {
        OriginalBitmapText(context.assets, "game_0", "bitmap_text/faithful-hd/game_0.png")
    }
    private val faithfulHudBig by lazy {
        OriginalBitmapText(context.assets, "game_1", "bitmap_text/faithful-hd/game_1.png")
    }
    private val referenceUi by lazy { ArcadeReferenceUi(faithfulHudSmall,faithfulHudBig) }
    private var faithfulStageHudLayout: FaithfulStageHudLayout? = null
    private fun matchHudSmall(g: Game) =
        if (assets.usesFaithfulArcadeArt(g.level, g.mode)) faithfulHudSmall else hudSmall
    private fun matchHudBig(g: Game) =
        if (assets.usesFaithfulArcadeArt(g.level, g.mode)) faithfulHudBig else hudBig
    private val trophy = assets.anim("trophy")
    private val hudCup = assets.anim("hud_cup")
    private val hudTimerPanel = assets.anim("hud_timer")
    private val hudTeamPanel = assets.anim("hud_team_panel")

    private val menuPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint().apply { isAntiAlias = true }
    private val text = Paint().apply {
        isAntiAlias = true; color = Color.WHITE; textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val outline = Paint().apply {
        isAntiAlias = true; color = Color.BLACK; textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private val buttons = mutableListOf<Button>()

    // trasformazione menu (176x208 originali -> schermo)
    private var ms = 1f
    private var moy = 0f
    private var mox = 0f

    // layout di gioco
    private var scale = 1f
    private var gameH = 0
    private var viewH = 0
    private var touchControls = TouchControls.forSurface(0f, 0f, 0f)
    private val joystick = JoystickInput()
    private val statusIconBounds = Rect()
    private val effectRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val stickRing = RectF()
    private val stickStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    @Volatile private var running = false
    @Volatile private var thread: Thread? = null
    @Volatile private var pulse = 0L
    private val displayClock = Choreographer.getInstance()
    // One pending display time, never a backlog of stale frames.
    private val onRefresh = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            pulse = frameTimeNanos
            LockSupport.unpark(thread)
            displayClock.postFrameCallback(this)
        }
    }
    private val input = java.util.ArrayDeque<MotionEvent>()
    private var hardwareSurface = false
    private var clockRestart = true
    private val timings = FrameWindow()
    private fun acquireFrame(): Canvas? {
        if (hardwareSurface && Build.VERSION.SDK_INT >= 26) {
            try {
                return holder.lockHardwareCanvas()
            } catch (ex: RuntimeException) {
                hardwareSurface = false
                android.util.Log.w("ArenaFrame", "Hardware canvas unavailable", ex)
            }
        }
        return holder.lockCanvas()
    }
    private var activityResumed = false
    private val arenaClock = FixedArenaClock()

    init { holder.addCallback(this) }

    // ---------------- ciclo ----------------
    override fun surfaceCreated(h: SurfaceHolder) {
        hardwareSurface = Build.VERSION.SDK_INT >= 26
        startPresentation()
    }
    override fun surfaceDestroyed(h: SurfaceHolder) = stopPresentation()

    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hgt: Int) {
        synchronized(lock) {
            val fit = min(w / MenuScreen.W.toFloat(), hgt / MenuScreen.H.toFloat())
            // The same fractional scale drives the HD artwork and touch targets.
            ms = fit
            mox = ((w - MenuScreen.W * ms) / 2f).roundToInt().toFloat()
            moy = ((hgt - MenuScreen.H * ms) / 2f).roundToInt().toFloat()
            scale = w.coerceAtLeast(1) / VIEW_W.toFloat()
            gameH = (hgt * 0.64f).toInt()
            viewH = (gameH / scale).toInt()
            cancelGameplayTouch()
            buttons.clear() // Previous hit boxes are in the old surface coordinates.
            touchControls = TouchControls.forSurface(w.toFloat(), hgt.toFloat(), gameH.toFloat())
            faithfulStageHudLayout = FaithfulStageHudLayout.create(w.toFloat(), hgt.toFloat(), gameH.toFloat())
            arcadeHudLayout = ArcadeHudLayout.create(w.toFloat(), hgt.toFloat(), gameH.toFloat(), remote = false)
            arcadeRemoteHudLayout = ArcadeHudLayout.create(w.toFloat(), hgt.toFloat(), gameH.toFloat(), remote = true)
        }
    }

    private fun startLoop() {
        if (thread != null) return
        pulse = 0L
        clockRestart = true
        running = true
        thread = Thread(this, "game-loop").also { it.start() }
        displayClock.postFrameCallback(onRefresh)
    }

    private fun startPresentation() {
        if (!activityResumed || !holder.surface.isValid || thread != null) return
        assets.setEffectsForeground(true)
        if (game?.paused != true) assets.startMusic(game?.finished != true)
        startLoop()
    }

    private fun stopPresentation() {
        assets.setEffectsForeground(false)
        running = false
        displayClock.removeFrameCallback(onRefresh)
        LockSupport.unpark(thread)
        thread?.join()
        thread = null
        synchronized(lock) {
            arenaClock.reset()
            cancelGameplayTouch()
            assets.pauseMusic()
        }
    }
    fun pause() { activityResumed = false; stopPresentation() }
    fun release() { pause(); assets.release() }
    fun resume() { activityResumed = true; startPresentation() }

    override fun run() {
        var last = 0L
        var skipLoad = false
        while (running) {
            val now = pulse
            if (now == 0L || now == last) {
                LockSupport.park()
                continue
            }
            val interval = if (last == 0L) 0L else now - last
            last = now
            val started = System.nanoTime()
            if (clockRestart) timings.reset()
            // Dispatch on the game thread. Never hold a Surface buffer during level loading.
            synchronized(lock) { consumeTouches() }
            if (!running) break
            val canvas = acquireFrame() ?: continue
            try {
                synchronized(lock) {
                    val elapsedNanos = if (clockRestart || skipLoad) 0L else interval
                    skipLoad = clockRestart && interval > 0L
                    clockRestart = false
                    val dt = (elapsedNanos / 1_000_000_000f).coerceIn(0f, 0.05f)
                    if (game?.paused != true) { t += dt; screenT += dt }
                    val match = game.takeIf { screen == Screen.PLAY }
                    val steps = arenaClock.consume(elapsedNanos, match != null && !match.finished && !match.paused)
                    match?.let { activeGame ->
                        repeat(steps) {
                            activeGame.update(FixedArenaClock.STEP_SECONDS)
                            if (!activeGame.human.alive || !activeGame.acceptsCommands) resetJoystick()
                        }
                        if (activeGame.finished && !resultAnnounced) {
                            cancelGameplayTouch()
                            resultAnnounced = true
                            if (activeGame.mode == Mode.BATTLE) {
                                series.record(activeGame.roundWinner)
                            } else {
                                val wasComplete = arcadeProgress.complete
                                if (arcadeProgress.recordOutcome(levelIndex, activeGame.won)) {
                                    campaignJustCompleted = !wasComplete && arcadeProgress.complete
                                    preferences.edit().putInt("arcade_cleared", arcadeProgress.completedMask).apply()
                                }
                            }
                            assets.playJingle(if (activeGame.won) "vittoria" else "sconfitta")
                        }
                    }
                    buttons.clear()
                    val offset = MenuMotion.transitionOffset(screenT, transitionDirection)
                    val sliding = offset != 0 && screen in listOf(Screen.MAIN, Screen.SELECT, Screen.MODES)
                    if (sliding) {
                        canvas.drawColor(Color.BLACK)
                        canvas.save()
                        canvas.clipRect(mox, moy, mox + MenuScreen.W * ms, moy + MenuScreen.H * ms)
                        canvas.translate(offset * ms, 0f)
                    }
                    when (screen) {
                        Screen.SPLASH -> drawSplash(canvas)
                        Screen.MAIN -> drawMain(canvas)
                        Screen.SELECT -> drawSelect(canvas)
                        Screen.MODES -> drawModes(canvas)
                        Screen.SETTINGS, Screen.CREDITS, Screen.HELP -> drawInfoMenu(canvas)
                        Screen.OPTIONS -> drawOptions(canvas)
                        Screen.ARCADE_LEVELS -> drawArcadeLevels(canvas)
                        Screen.PLAY -> drawPlay(canvas)
                    }
                    if (sliding) { canvas.restore(); buttons.clear() }
                }
            } finally { holder.unlockCanvasAndPost(canvas) }
            if (screen == Screen.PLAY && game?.acceptsCommands == true && !skipLoad) {
                timings.posted(System.nanoTime(),started)?.let { report ->
                    android.util.Log.i("ArenaFrame","hw=$hardwareSurface $report")
                }
            } else timings.reset()
        }
    }

    private fun go(s: Screen) {
        val sequence = listOf(Screen.MAIN, Screen.SELECT, Screen.MODES)
        val from = sequence.indexOf(screen); val to = sequence.indexOf(s)
        transitionDirection = if (from >= 0 && to >= 0) (to - from).coerceIn(-1, 1) else 0
        screen = s; screenT = 0f; cancelGameplayTouch(); menuNotice = ""
        if (s == Screen.OPTIONS) optionFocus = 2
        buttons.clear()
        if (s != Screen.PLAY) assets.playMusic("menu")
    }

    // ---------------- utilità menu (coordinate 176x208) ----------------
    private fun mx(x: Float) = x * ms + mox
    private fun my(y: Float) = y * ms + moy

    private fun drawMenuBg(c: Canvas, index: Int, tt: Float = screenT) {
        c.drawColor(Color.BLACK)
        c.save()
        c.translate(mox, moy)
        c.scale(ms, ms)
        c.clipRect(0, 0, MenuScreen.W, MenuScreen.H)
        assets.menuScreen(index).draw(c, tt, menuPaint)
        c.restore()
    }

    /** Testo con contorno, in coordinate del menu; size in pixel originali. */
    @Suppress("UNUSED_PARAMETER")
    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int = Color.WHITE) {
        // font originali: size >= 10 -> grande dorato, altrimenti piccolo bianco (y = linea di base)
        val f = if (size >= 10f) fontBig else fontSmall
        val fit = min(1f, 170f / maxOf(1f, f.measure(s)))
        val top = y - f.height * fit * 0.8f
        f.draw(c, s, mx(x), my(top), ms * fit, centered = true)
    }

    /** Testo con font originale in coordinate schermo, centrato e adattato alla larghezza massima. */
    private fun screenText(c: Canvas, f: OriginalBitmapText, s: String, cx: Float, top: Float, pxScale: Float, maxW: Float) {
        val k = min(pxScale, maxW / maxOf(1f, f.measure(s)))
        f.draw(c, s, cx, top, k, centered = true)
    }

    /** Voce di menu su una barra scura con la bomba originale come indicatore. */
    private fun menuItem(c: Canvas, s: String, y: Float, action: () -> Unit) {
        val r = RectF(mx(18f), my(y - 11f), mx(158f), my(y + 5f))
        fill.color = Color.argb(170, 0, 0, 30)
        c.drawRoundRect(r, 6 * ms, 6 * ms, fill)
        fill.color = Color.argb(255, 120, 140, 255)
        fill.style = Paint.Style.STROKE; fill.strokeWidth = ms
        c.drawRoundRect(r, 6 * ms, 6 * ms, fill)
        fill.style = Paint.Style.FILL
        label(c, s, 92f, y, 10f)
        val b = Rect(mx(6f).toInt(), my(y - 13f).toInt(), mx(26f).toInt(), my(y + 7f).toInt())
        menuBomb.drawIn(c, ((t * 3).toInt()) % 2, b, pixel)
        buttons += Button(r, "", 0, action)
    }

    private fun arrowButton(c: Canvas, s: String, x: Float, y: Float, action: () -> Unit) {
        val r = RectF(mx(x - 9f), my(y - 10f), mx(x + 9f), my(y + 8f))
        fill.color = Color.argb(170, 0, 0, 30)
        c.drawRoundRect(r, 5 * ms, 5 * ms, fill)
        label(c, s, x, y + 2f, 12f, Color.rgb(255, 200, 60))
        buttons += Button(r, "", 0) { action(); assets.play("menu_move") }
    }

    // ---------------- tre menu ricostruiti da screenshot ----------------
    // Coordinate native 176x208: tutti gli elementi restano interattivi e scalano insieme.
    private fun originalBg(c: Canvas, index: Int) {
        c.drawColor(Color.BLACK)
        c.save()
        c.translate(mox, moy)
        c.scale(ms, ms)
        c.clipRect(0, 0, MenuScreen.W, MenuScreen.H)
        assets.menuScreen(index).drawOriginalLayout(c, screenT, menuPaint, menuSpark)
        c.restore()
    }

    private fun originalText(c: Canvas, value: String, x: Float, top: Float,
                             f: OriginalBitmapText = fontPink, size: Float = 1f, maxWidth: Float = 170f) {
        val k = min(size, maxWidth / maxOf(1f, f.measure(value)))
        f.draw(c, value, mx(x), my(top), ms * k, centered = true)
    }

    private fun hit(l: Float, y: Float, r: Float, bottom: Float, action: () -> Unit) {
        buttons += Button(RectF(mx(l), my(y), mx(r), my(bottom)), "", 0, action)
    }

    private fun menuNotice(message: String) {
        menuNotice = message; noticeUntil = t + 2.8f
        assets.play("menu_abort")
    }

    private fun drawNotice(c: Canvas) {
        if (t >= noticeUntil || menuNotice.isEmpty()) return
        fill.color = Color.argb(220, 10, 10, 35)
        c.drawRect(mx(4f), my(47f), mx(172f), my(64f), fill)
        originalText(c, menuNotice, 88f, 50f, fontSmall, 1f, 164f)
    }

    private fun drawSplash(c: Canvas) {
        val first = screenT < 2.5f
        drawMenuBg(c, if (first) 0 else 1, if (first) screenT else screenT - 2.5f)
        if (screenT > 5f) { go(Screen.MAIN); return }
        buttons += Button(RectF(0f, 0f, width.toFloat(), height.toFloat()), "", 0) { go(Screen.MAIN) }
    }

    private fun drawMain(c: Canvas) {
        originalBg(c, 10)
        originalText(c, "VERSION 1.1", 88f, 62f, fontSmall, .95f)
        val names = listOf("SINGLE PLAYER", "MULTIPLAYER", "OPTIONS", "CREDITS", "HELP", "EXIT")
        val tops = floatArrayOf(123f, 138f, 154f, 166f, 178f, 190f)
        for (i in names.indices) {
            originalText(c, names[i], 88f, tops[i], if (i == mainSelection) fontBig else fontPink,
                if (i < 2) 1f else .83f)
            hit(16f, tops[i], 160f, if (i == names.lastIndex) 208f else tops[i+1]) {
                mainSelection = i; assets.play("menu_select")
                when (i) {
                    0, 1 -> {
                        multiplayerMenu = i == 1; mode = Mode.BATTLE; optCtf = false; optDomination = false; optLms = false
                        levelIndex = 0; modeSelection = if (multiplayerMenu) 1 else 0; heroColorFocus = false; go(Screen.SELECT)
                    }
                    2 -> go(Screen.SETTINGS)
                    3 -> go(Screen.CREDITS)
                    4 -> go(Screen.HELP)
                    5 -> post { (context as? android.app.Activity)?.finish() }
                }
            }
        }
    }

    private fun header(c: Canvas, right: Boolean, titleOverride: String? = null) {
        val bx = if (right) 134 else 0
        val title = titleOverride ?: if (multiplayerMenu) "MULTIPLAYER" else if (right) "SINGLE PLAYER" else "SINGLEPLAYER"
        menuBomb.drawIn(c, MenuMotion.originalBombFrame(screenT, right),
            Rect(mx(bx.toFloat()).toInt(), my(0f).toInt(), mx(bx+40f).toInt(), my(40f).toInt()), pixel)
        originalText(c, title, if (right) 66f else 100f, 12f, fontCyan, 1.05f, 128f)
        c.save()
        c.clipRect(mx(0f), my(0f), mx(176f), my(208f))
        val flame = MenuMotion.smallFuse(screenT, bx, 0)
        drawMenuSpark(c, flame.x.toFloat(), flame.y.toFloat(), 16, screenT, flame.alpha, if (right) 0 else 1)
        // Native object anchors recovered from menu003 (67,33) and (56,12).
        // menu004's header is mirrored in the current reference layout; mirror its anchors too.
        val stars = if (right) MODE_STARS else HERO_STARS
        for (i in stars.indices) {
            val a = stars[i]
            val phase = screenT + i * .43f
            drawMenuSpark(c, a.first, a.second, 32, phase, 255)
        }
        c.restore()
    }

    private fun drawMenuSpark(c: Canvas, x: Float, y: Float, size: Int, seconds: Float, alpha: Int, wait: Int = 0) {
        val half = size / 2f
        sparkPaint.alpha = alpha
        menuSpark.drawIn(c, MenuMotion.originalSparkFrame(seconds, wait),
            Rect(mx(x-half).toInt(), my(y-half).toInt(), mx(x+half).toInt(), my(y+half).toInt()), sparkPaint)
        sparkPaint.alpha = 255
    }

    private fun drawSelect(c: Canvas) {
        originalBg(c, 3); header(c, false)
        val xs = floatArrayOf(22f, 59f, 90f, 123f)
        val ys = floatArrayOf(75f, 68f, 68f, 70f)
        // Tutte le quattro illustrazioni originali: selezionato a colori, gli altri oscurati.
        for (i in CHARS.indices) {
            val art = assets.selectionPortrait(CHARS[i], color)
            art.drawIn(c, 0, Rect(mx(xs[i]).toInt(), my(ys[i]).toInt(),
                mx(xs[i]+art.w).toInt(), my(ys[i]+art.h).toInt()), if (i == charIndex) pixel else darkArt)
            hit(xs[i], 65f, min(176f, xs[i]+art.w), 135f) {
                charIndex = i; heroColorFocus = false; assets.play("menu_move")
            }
        }
        originalText(c, "SELECT HERO", 88f, 135f, if (!heroColorFocus) fontBig else fontPink, .84f, 80f)
        drawArrow(c, 43f, 141f, false, !heroColorFocus)
        drawArrow(c, 133f, 141f, true, !heroColorFocus)
        hit(32f, 135f, 57f, 150f) { charIndex = (charIndex+3)%4; heroColorFocus = false; assets.play("menu_move") }
        hit(119f, 135f, 145f, 150f) { charIndex = (charIndex+1)%4; heroColorFocus = false; assets.play("menu_move") }
        hit(57f, 135f, 119f, 150f) { charIndex = (charIndex+1)%4; heroColorFocus = false; assets.play("menu_move") }
        drawSwatches(c)
        originalText(c, "SELECT COLOR", 88f, 170f, if (heroColorFocus) fontBig else fontPink, .83f, 84f)
        drawArrow(c, 40f, 176f, false, heroColorFocus)
        drawArrow(c, 136f, 176f, true, heroColorFocus)
        val n = assets.playerPalettes.size
        hit(27f, 169f, 54f, 188f) { color = (color+n-1)%n; heroColorFocus = true; assets.play("menu_move") }
        hit(122f, 169f, 149f, 188f) { color = (color+1)%n; heroColorFocus = true; assets.play("menu_move") }
        originalText(c, "BACK", 30f, 192f, fontPink, .85f)
        originalText(c, "PROCEED", 136f, 192f, fontPink, .85f)
        hit(0f, 190f, 64f, 208f) { assets.play("menu_abort"); go(Screen.MAIN) }
        hit(104f, 190f, 176f, 208f) { assets.play("menu_select"); go(Screen.MODES) }
    }

    private fun drawArrow(c: Canvas, x: Float, y: Float, right: Boolean, gold: Boolean) {
        val d = if (right) 1f else -1f
        fun path(dx: Float, dy: Float): android.graphics.Path = android.graphics.Path().apply {
            moveTo(mx(x+d*5f+dx), my(y+dy)); lineTo(mx(x-d*1f+dx),my(y-6f+dy))
            lineTo(mx(x-d*1f+dx),my(y-3f+dy)); lineTo(mx(x-d*5f+dx),my(y-3f+dy))
            lineTo(mx(x-d*5f+dx),my(y+3f+dy)); lineTo(mx(x-d*1f+dx),my(y+3f+dy))
            lineTo(mx(x-d*1f+dx),my(y+6f+dy)); close()
        }
        fill.color = Color.BLACK; c.drawPath(path(0f,1.1f),fill)
        fill.color = if (gold) Color.rgb(255,198,54) else Color.rgb(212,81,185); c.drawPath(path(0f,0f),fill)
    }

    private fun drawSwatches(c: Canvas) {
        // I nove colori realmente decodificati. L'ultimo riquadro grigio della reference non ha
        // ancora una palette identificata: viene visualizzato ma non è selezionabile.
        val palettes = assets.playerPalettes
        for (i in 0..palettes.size) {
            val x = 34f+i*11f; val y = 151f
            val pal = palettes.getOrNull(i)
            val selected = i == color
            fill.color = Color.BLACK; c.drawRect(mx(x), my(y), mx(x+11f), my(y+18f), fill)
            val primary = pal?.get(10) ?: Color.rgb(146,146,150)
            val secondary = pal?.get(6) ?: Color.rgb(55,55,60)
            fill.color = primary; c.drawRect(mx(x+1f),my(y+1f),mx(x+10f),my(y+17f),fill)
            fill.color = secondary
            val triangle = android.graphics.Path().apply {
                moveTo(mx(x+10f),my(y+11f)); lineTo(mx(x+10f),my(y+17f)); lineTo(mx(x+4f),my(y+17f)); close()
            }; c.drawPath(triangle,fill)
            if (!selected) { fill.color = Color.argb(95,0,0,0); c.drawRect(mx(x+1f),my(y+1f),mx(x+10f),my(y+17f),fill) }
            else { fill.color = Color.rgb(200,240,255); fill.style = Paint.Style.STROKE; fill.strokeWidth = ms
                c.drawRect(mx(x+1f),my(y+1f),mx(x+10f),my(y+17f),fill); fill.style = Paint.Style.FILL }
            if (pal != null) hit(x,y,x+11f,y+18f) { color = i; heroColorFocus = true; assets.play("menu_move") }
        }
    }

    private fun drawModes(c: Canvas) {
        originalBg(c, 4); header(c, true)
        val names = listOf("ARCADE", "DEATHMATCH", "LAST MAN STANDING", "CAPTURE THE FLAG", "DOMINATION", "BACK")
        val tops = floatArrayOf(107f, 129f, 145f, 161f, 177f, 193f)
        val centers = floatArrayOf(43f, 62f, 63f, 64f, 77f, 78f)
        for (i in names.indices) {
            val size = if (i == 0) 1f else .82f
            originalText(c, names[i], centers[i], tops[i], if (i == modeSelection) fontBig else fontPink, size, if(i==0) 83f else 126f)
            hit(0f,tops[i],140f,if(i==names.lastIndex)208f else tops[i+1]) {
                modeSelection = i
                when (i) {
                    0 -> if (multiplayerMenu) menuNotice("ARCADE: SINGLE PLAYER ONLY") else {
                        mode = Mode.ADVENTURE; optCtf = false; optDomination = false; optLms = false
                        levelIndex = arcadeProgress.suggestedIndex()
                        assets.play("menu_select"); go(Screen.OPTIONS)
                    }
                    1, 2, 3, 4 -> { mode = Mode.BATTLE; optCtf = i == 3; optDomination = i == 4; optLms = i == 2; levelIndex = 0; assets.play("menu_select"); go(Screen.OPTIONS) }
                    5 -> { assets.play("menu_abort"); go(Screen.SELECT) }
                }
            }
        }
        if (multiplayerMenu) originalText(c,"LOCAL CPU MATCHES",88f,37f,fontSmall,.85f)
        drawNotice(c)
    }

    private fun drawInfoMenu(c: Canvas) {
        originalBg(c, 3)
        val name = when(screen) { Screen.SETTINGS -> "OPTIONS"; Screen.CREDITS -> "CREDITS"; else -> "HELP" }
        originalText(c,name,88f,12f,fontCyan,1f)
        when (screen) {
            Screen.SETTINGS -> {
                originalText(c,if(arenaLighting) "ARENA LIGHT ON" else "ARENA LIGHT OFF",88f,160f,fontBig,.72f)
                hit(20f,155f,156f,181f) {
                    arenaLighting = !arenaLighting
                    preferences.edit().putBoolean("arena_lighting",arenaLighting).apply()
                    assets.play("menu_move")
                }
                originalText(c,if(assets.musicOn) "MUSIC ON" else "MUSIC OFF",88f,131f,fontBig,.9f)
                hit(20f,128f,156f,153f) {
                    assets.musicOn = !assets.musicOn
                    preferences.edit().putBoolean("music_on", assets.musicOn).apply()
                    assets.play("menu_move")
                }
            }
            Screen.CREDITS -> {
                originalText(c,"INFINITE DREAMS",88f,125f,fontBig,.75f)
                originalText(c,"ORIGINAL GAME: 2004",88f,148f,fontSmall)
                originalText(c,"ANDROID FAN PORT",88f,163f,fontSmall)
            }
            else -> {
                originalText(c,"DRAG THE JOYSTICK TO MOVE",88f,130f,fontSmall)
                originalText(c,"TAP THE BOMB TO DROP IT",88f,146f,fontSmall)
                originalText(c,"MULTIPLAYER: LOCAL CPU",88f,162f,fontSmall)
            }
        }
        originalText(c,"BACK",30f,192f,fontPink,.85f)
        hit(0f,190f,72f,208f) { assets.play("menu_abort"); go(Screen.MAIN) }
    }

    private fun bigButton(c: Canvas, s: String, action: () -> Unit) {
        val r = RectF(mx(52f), my(181f), mx(124f), my(201f))
        fill.color = Color.rgb(200, 70, 20)
        c.drawRoundRect(r, 6 * ms, 6 * ms, fill)
        label(c, s, 88f, 196f, 12f)
        buttons += Button(r, "", 0, action)
    }

    private fun drawArcadeLevels(c: Canvas) {
        originalBg(c, 3)
        originalText(c, "ARCADE STAGES", 88f, 11f, fontCyan)
        originalText(c, "${arcadeProgress.completedCount}/${ArenaCatalog.adventure.size} CLEARED",
            88f, 26f, fontSmall, .85f)
        val suggested = arcadeProgress.suggestedIndex()
        for (index in ArenaCatalog.adventure.indices) {
            val card = ArcadeStageLayout.card(index)
            val cleared = arcadeProgress.isCleared(index)
            val selected = index == levelIndex
            val next = index == suggested && !arcadeProgress.complete
            val left = card.left.toFloat(); val top = card.top.toFloat()
            val right = card.right.toFloat(); val bottom = card.bottom.toFloat()
            fill.color = when {
                selected -> Color.rgb(41, 66, 101)
                cleared -> Color.rgb(21, 69, 48)
                else -> Color.rgb(26, 28, 55)
            }
            c.drawRoundRect(mx(left), my(top), mx(right), my(bottom), 3f * ms, 3f * ms, fill)
            fill.color = when {
                selected -> Color.rgb(151, 221, 255)
                next -> Color.rgb(230, 173, 63)
                else -> Color.rgb(76, 82, 115)
            }
            fill.strokeWidth = ms
            fill.style = Paint.Style.STROKE
            c.drawRoundRect(mx(left), my(top), mx(right), my(bottom), 3f * ms, 3f * ms, fill)
            fill.style = Paint.Style.FILL
            originalText(c, (index + 1).toString(), card.centerX, top + 2f,
                if (selected || next) fontBig else fontPink, .72f, 43f)
            if (cleared) originalText(c, "CLEAR", card.centerX, top + 12f, fontSmall, .61f, 43f)
            else if (next) originalText(c, "NEXT", card.centerX, top + 12f, fontSmall, .61f, 43f)
            hit(left, top, right, bottom) {
                levelIndex = card.index
                assets.play("menu_select")
                go(Screen.OPTIONS)
            }
        }
        originalText(c, "BACK", 30f, 192f, fontPink, .8f)
        hit(0f, 190f, 64f, 208f) { assets.play("menu_abort"); go(Screen.OPTIONS) }
    }

    // ---------------- opzioni della partita multiplayer ----------------
    private fun drawOptions(c: Canvas) {
        if (mode == Mode.ADVENTURE) {
            originalBg(c, 3)
            originalText(c, "ARCADE", 88f, 12f, fontCyan)
            val list = levelList()
            originalText(c, "SELECT STAGE", 88f, 123f, fontCyan, .85f, 110f)
            hit(33f, 118f, 143f, 137f) { assets.play("menu_select"); go(Screen.ARCADE_LEVELS) }
            label(c, "STAGE ${levelIndex + 1}/${list.size}", 88f, 151f, 8f)
            val progress = if (arcadeProgress.isCleared(levelIndex)) "CLEARED" else "PROGRESS"
            originalText(c, "$progress ${arcadeProgress.completedCount}/${list.size}", 88f, 166f, fontSmall, .8f)
            arrowButton(c, "<", 30f, 148f) { levelIndex = (levelIndex + list.size - 1) % list.size }
            arrowButton(c, ">", 146f, 148f) { levelIndex = (levelIndex + 1) % list.size }
            originalText(c,"BACK",30f,192f,fontPink,.8f)
            hit(0f,190f,58f,208f) { go(Screen.MODES) }
            originalText(c,"START",138f,192f,fontBig,.85f)
            hit(112f,190f,176f,208f) { newMatch() }
            return
        }
        // Menu 005 / 012 contain five navigable text objects in the original data.
        // The menu 006 handset bars are not a seven-row settings grid.
        val menuId = if (multiplayerMenu) 12 else 5
        originalBg(c, menuId)
        val modeName = when {
            optLms -> "LAST MAN STANDING"
            optDomination -> "DOMINATION"
            optCtf -> "CAPTURE THE FLAG"
            else -> "DEATHMATCH"
        }
        header(c, true, modeName)
        val list = levelList()
        levelIndex = levelIndex.coerceIn(0, list.lastIndex)
        optCpus = optCpus.coerceIn(1, Level.maxCpus(list[levelIndex]))
        val timeIndex = if (optLms) optLmsTime else if (optDomination) optDominationTime else optTime
        val timeText = if (TIMES[timeIndex] == 0) "UNLIMITED" else "${TIMES[timeIndex] / 60}:00"
        val rows = listOf(
            "DIFFICULTY: ${listOf("EASY", "NORMAL", "HARD")[optDiff]}" to 2,
            "TIME: $timeText" to 3,
            (if (optLms || optDomination || optCtf) "CUPS TO WIN: ${WINS[optWins]}" else "POINTS: ${SCORE_LIMITS[optScore]}") to 4,
            "BONUSES: ${listOf("FEW", "NORMAL", "MANY")[optBonus]}" to 5,
            "BLOCKS: ${listOf("FAST", "NORMAL", "SLOW")[optRegrow]}" to 6
        )
        // The text object anchors are recovered from menu_original_objects.json.
        // Mapping labels to those anchors and the two Android-local selectors is provisional.
        val anchors = if (menuId == 12) listOf(47f to 114f, 65f to 134f, 65f to 150f, 67f to 166f, 79f to 182f)
                      else listOf(54f to 118f, 64f to 134f, 68f to 150f, 72f to 166f, 78f to 182f)
        for (i in rows.indices) {
            val (value, setting) = rows[i]
            val (cx, cy) = anchors[i]
            if (setting == 4 && !optLms && !optDomination && !optCtf) {
                // Deathmatch: limite punti del round e coppe della serie, separati.
                originalText(c, "POINTS: ${SCORE_LIMITS[optScore]}", 44f, cy-7f,
                    if (optionFocus == 4) fontBig else fontPink, .76f, 82f)
                originalText(c, "CUPS: ${WINS[optWins]}", 132f, cy-7f,
                    if (optionFocus == 8) fontBig else fontPink, .76f, 82f)
                hit(0f, cy-8f, 88f, cy+8f) { optionFocus=4; changeOption(4); assets.play("menu_move") }
                hit(88f, cy-8f, 176f, cy+8f) { optionFocus=8; changeOption(8); assets.play("menu_move") }
                continue
            }
            val maxW = (2f * min(cx, 176f - cx) - 4f).coerceAtMost(150f)
            val font = if (optionFocus == setting) fontBig else fontPink
            originalText(c, value, cx, cy - 7f, font, .76f, maxW)
            hit(0f, cy - 8f, 176f, cy + 8f) {
                optionFocus = setting; changeOption(setting); assets.play("menu_move")
            }
        }
        // CPU and arena are Android-local controls, above the five original rows.
        originalText(c, "CPU: $optCpus", 88f, 60f, if (optionFocus == 1) fontBig else fontPink, .85f, 104f)
        drawArrow(c, 30f, 67f, false, optionFocus == 1)
        drawArrow(c, 146f, 67f, true, optionFocus == 1)
        hit(10f, 57f, 49f, 79f) {
            optionFocus = 1; optCpus = if (optCpus <= 1) Level.maxCpus(list[levelIndex]) else optCpus - 1; assets.play("menu_move")
        }
        hit(49f, 57f, 166f, 79f) { optionFocus = 1; changeOption(1); assets.play("menu_move") }
        originalText(c, "ARENA ${levelIndex + 1}/${list.size}", 88f, 84f, if (optionFocus == 7) fontBig else fontPink, .85f, 104f)
        drawArrow(c, 30f, 91f, false, optionFocus == 7)
        drawArrow(c, 146f, 91f, true, optionFocus == 7)
        hit(10f, 81f, 49f, 102f) { optionFocus = 7; levelIndex = (levelIndex + list.size - 1) % list.size; assets.play("menu_move") }
        hit(49f, 81f, 166f, 102f) { optionFocus = 7; levelIndex = (levelIndex + 1) % list.size; assets.play("menu_move") }
        originalText(c, "BACK", 30f, 193f, fontPink, .85f, 56f)
        hit(0f, 192f, 70f, 208f) { assets.play("menu_abort"); go(Screen.MODES) }
        originalText(c, "START", 138f, 193f, fontBig, .85f, 70f)
        hit(106f, 192f, 176f, 208f) { newMatch() }
    }

    private fun changeOption(i: Int) {
        when (i) {
            0 -> { go(Screen.MODES) }
            1 -> optCpus = optCpus % Level.maxCpus(levelList()[levelIndex]) + 1
            2 -> optDiff = (optDiff + 1) % DIFF.size
            3 -> if (optLms) { optLmsTime = (optLmsTime + 1) % TIMES.size } else if (optDomination) { optDominationTime = (optDominationTime + 1) % TIMES.size } else { optTime = (optTime + 1) % TIMES.size }
            4 -> if (optLms || optDomination || optCtf) { optWins = (optWins + 1) % WINS.size } else { optScore = (optScore + 1) % SCORE_LIMITS.size }
            5 -> optBonus = (optBonus + 1) % BONUS_NAMES.size
            6 -> optRegrow = (optRegrow + 1) % REGROW_NAMES.size
            8 -> optWins = (optWins + 1) % WINS.size
        }
    }

    private fun levelList() = when {
        mode == Mode.ADVENTURE -> Level.ADVENTURE_LEVELS
        optDomination -> Level.DOMINATION_LEVELS
        optCtf -> Level.CTF_LEVELS
        else -> Level.BATTLE_LEVELS
    }

    private fun options() = MatchOptions(optCtf, optCpus.coerceAtMost(Level.maxCpus(levelList()[levelIndex])), optDiff, TIMES[if (optLms) optLmsTime else if (optDomination) optDominationTime else optTime], WINS[optWins], optBonus, optRegrow, SCORE_LIMITS[optScore], optDomination, Original.DOMINATION_LIMIT, lastManStanding = optLms)

    /** Nuova partita: il nuovo Game inizializza a zero i punteggi. */
    private fun newMatch() { series.reset(); startGame() }

    private fun startGame() {
        buttons.clear()
        val g = Game(assets, mode, levelList()[levelIndex], CHARS[charIndex], color, options(), aiSessionRandom = aiSessionRandom)
        game = g
        arenaClock.reset()
        // Neither level decoding nor shader warm-up is playable time.
        clockRestart = true
        resultAnnounced = false
        campaignJustCompleted = false
        preferences.edit().putInt("hero", charIndex).putInt("hero_color", color).apply()
        screen = Screen.PLAY; screenT = 0f; cancelGameplayTouch()
        assets.play("menu_select")
        assets.playMusic(GameMusic.track(g.mode, g.ctf, g.level.music, series.round))
        assets.startMusic()
    }

    // ---------------- partita ----------------
    private fun drawPlay(c: Canvas) {
        val g = game ?: return
        c.drawColor(Color.BLACK)
        val p = g.cameraTarget()
        val fraction = if (g.paused || g.finished) 1f else arenaClock.fraction
        val viewW = VIEW_W
        val lw = g.level.width; val lh = g.level.height
        val camX = if (lw <= viewW) -(viewW - lw) / 2f else (p.renderX(fraction) - viewW / 2f).coerceIn(0f, (lw - viewW).toFloat())
        val camY = if (lh <= viewH) -(viewH - lh) / 2f else (p.renderY(fraction) - viewH / 2f).coerceIn(0f, (lh - viewH).toFloat())
        c.save()
        c.clipRect(0, 0, width, gameH)
        c.scale(scale, scale)
        c.translate(-camX, -camY)
        g.draw(c, pixel, arenaLighting, fraction, camX, camY, viewW.toFloat(), viewH.toFloat())
        c.restore()

        val modernLayout = if (assets.previewRedesign && g.mode == Mode.ADVENTURE && g.level.index == 0 &&
            g.level.sourceSha256 == ArenaBrickArt.STAGE_SHA)
            (if (g.human.remote) arcadeRemoteHudLayout else arcadeHudLayout) else null
        val modernArt = if (modernLayout != null) arcadeHudArt else null
        if (modernArt != null && modernLayout != null) {
            modernArt.header(c, width.toFloat(), height.toFloat(), modernLayout, g)
            if (!g.roundConcluded) modernLayout.menu.let { box ->
                addButton(box.left, box.top, box.right, box.bottom, "", 0) { toggleMatchPause() }
            }
        } else drawHud(c, g)
        if (g.paused) {
            buttons.clear()
            if (modernArt == null) drawPause(c, matchHudBig(g))
            else modernArt.pause(c, width.toFloat(), gameH.toFloat()).let { dialog ->
                dialog.leave.let { b -> addButton(b.left, b.top, b.right, b.bottom, "", 0) { leaveMatch() } }
                dialog.resume.let { b -> addButton(b.left, b.top, b.right, b.bottom, "", 0) { toggleMatchPause() } }
            }
            drawButtons(c)
            return
        }
        if (g.acceptsCommands && (g.human.alive || g.mode == Mode.ADVENTURE)) {
            if (modernArt == null) drawControls(c, g)
            else {
                modernArt.controls(c, touchControls, joystick, g.human.alive, gameplayBomb, t)
                drawDetonate(c, g, modernArt)
            }
            if (g.human.alive && modernArt == null) drawActiveRewards(c,g)
        }
        if (g.finished) drawResult(c, g)
        drawButtons(c)
    }

    // The strip between the thumb controls is outside the world and the detonate target.
    // Leave the slots stable as temporary effects change.
    private fun drawActiveRewards(c: Canvas, g: Game) {
        val f = g.human
        if (!f.remote && !f.kick && !f.hasSpeedPickup && f.temporary == null) return
        val stick = touchControls.stick
        val bomb = touchControls.bomb
        val left = stick.x + stick.radius * TouchControls.STICK_HIT_MARGIN
        val right = bomb.x - bomb.radius * TouchControls.BOMB_HIT_MARGIN
        val mid = (left+right)*.5f
        val pitch = min((right-left)*.49f, bomb.radius*.68f)
        if (pitch < 4f) return
        val side = (pitch*.84f).toInt()
        fun badge(name: String, col: Int, row: Int, time: Float = -1f) {
            val x = mid+(col-.5f)*pitch
            val y = bomb.y+(row-.5f)*pitch
            val l = (x-side*.5f).roundToInt()
            val top = (y-side*.5f).roundToInt()
            statusIconBounds.set(l,top,l+side,top+side)
            g.rewardIcon(name).drawIn(c,0,statusIconBounds,pixel)
            if (time >= 0f) {
                effectRing.strokeWidth = maxOf(1.5f,pitch*.065f)
                effectRing.color = if (time < .25f) 0xffff815a.toInt() else 0xffffd483.toInt()
                val r = pitch*.45f
                c.drawArc(x-r,y-r,x+r,y+r,-90f,360f*time,false,effectRing)
            }
        }
        if (f.remote) badge("remote",0,0)
        if (f.kick) badge("kick",1,0)
        if (f.hasSpeedPickup) badge("speed",0,1)
        f.temporary?.let { badge(it,1,1,f.remainingEffect) }
    }

    private fun drawHud(c: Canvas, g: Game) {
        if (assets.usesFaithfulLaterArcade(g.level, g.mode)) {
            drawLaterArcadeHud(c, g)
            return
        }
        val faithful = faithfulStageHudLayout
        if (faithful != null && assets.usesFaithfulStageOne(g.level, g.mode)) {
            referenceUi.deck(c,width.toFloat(),gameH.toFloat(),height.toFloat())
            referenceUi.status(c,g,assets,width.toFloat(),gameH.toFloat())
            if (!g.roundConcluded && !g.paused) faithful.menu.let { box ->
                referenceUi.action(c,box,"MENU")
                addButton(box.left, box.top, box.right, box.bottom, "", 0) { toggleMatchPause() }
            }
            return
        }
        val w = width.toFloat()
        if (g.domination || g.lastManStanding || g.ctf || g.deathmatch) {
            if (g.domination) drawDominationHud(c, g) else if (g.ctf) drawCtfHud(c, g) else if (g.deathmatch) drawDeathmatchHud(c, g) else drawLmsHud(c, g)
            if (!g.roundConcluded) addButton(w * 0.78f, gameH + height * 0.015f, w * 0.97f, gameH + height * 0.065f, "MENU", Color.rgb(60, 60, 110)) {
                toggleMatchPause()
            }
            return
        }
        fill.color = Color.rgb(20, 20, 40)
        c.drawRect(0f, gameH.toFloat(), w, height.toFloat(), fill)
        fill.color = Color.rgb(120, 140, 255)
        c.drawRect(0f, gameH.toFloat(), w, gameH + 4f, fill)
        val p = g.human
        val y = gameH + height * 0.012f
        val tl = g.timeLeft
        val seconds = if (g.deathmatch || g.domination) kotlin.math.ceil(tl).toInt() else tl.toInt()
        val clock = if (tl < 0f) "--:--" else "%02d:%02d".format(seconds / 60, seconds % 60)
        val info = if (g.mode == Mode.BATTLE) {
            if (g.ctf) "$clock  SQUADRE ${g.captures[0]} - ${g.captures[1]}"
            else "$clock  PUNTI ${p.deathmatchScore}/${g.options.scoreLimit}"
        } else "VITE: ${maxOf(p.lives, 0)}  CHIAVI: ${if (p.keys.isEmpty()) "-" else p.keys.sorted().joinToString(" ")}"
        val font = matchHudSmall(g)
        val hs = scale * 0.6f
        screenText(c, font, info, w * 0.39f, y, hs, w * 0.74f)
        val vel = if (p.speed > Original.BASE_SPEED) 2 else 1
        val line2 = if (g.mode == Mode.ADVENTURE) {
            val life = "LIFE".mapIndexed { i, ch -> if (p.letters[i]) ch else '-' }.joinToString("")
            "PUNTI ${p.score}  $life  B${p.maxBombs} F${p.range} V$vel"
        } else if (!p.alive) "SPETTATORE: ${g.cameraTarget().character.uppercase()}" else "BOMBE ${p.maxBombs}  FUOCO ${p.range}  VEL $vel"
        screenText(c, font, line2, w * 0.39f, y + font.height * hs * 1.25f, hs, w * 0.74f)
        if (g.deathmatch) {
            val board = g.fighters.joinToString("  ") { "${if (it === p) "TU" else it.character.take(3).uppercase()} ${g.battleScore(it)}" }
            screenText(c, font, board, w * 0.39f, y + font.height * hs * 2.5f, hs, w * 0.74f)
        }
        if (!g.roundConcluded) addButton(w * 0.78f, gameH + height * 0.015f, w * 0.97f, gameH + height * 0.065f, "MENU", Color.rgb(60, 60, 110)) {
            toggleMatchPause()
        }
    }

    private fun drawLaterArcadeHud(c: Canvas, g: Game) {
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = w / 176f
        val hero = g.human
        val row = gameH + h * .011f
        referenceUi.deck(c,w,gameH.toFloat(),h)

        val labels = if (hero.keys.isEmpty()) "-" else hero.keys.sorted().joinToString(" ")
        val lives = maxOf(hero.lives, 0)
        val life = "LIFE".mapIndexed { i, ch -> if (hero.letters[i]) ch else '-' }.joinToString("")
        val size = minOf(12f * unit, h * .041f).toInt()
        val iconY = row.toInt()
        fun icon(a: Anim, x: Float) {
            val sx = (x * unit).toInt()
            statusIconBounds.set(sx, iconY, sx + size, iconY + size)
            a.drawIn(c, 0, statusIconBounds, pixel)
        }
        icon(assets.stageStatusPortrait(g), 5f)
        icon(assets.stageKey(g.level,g.mode), 48f)
        icon(assets.pickup(g.level,g.mode,"bomb"), 91f)
        icon(assets.pickup(g.level,g.mode,"fire"), 108f)
        val k = minOf(unit * .58f, h * .024f / faithfulHudSmall.height)
        val first = row + size * .32f
        val second = row + size + 1f
        fun label(value: String, left: Float, right: Float, top: Float) {
            val fitted = minOf(k, (right-left)*unit / maxOf(1f, faithfulHudSmall.measure(value)))
            faithfulHudSmall.draw(c,value,left*unit,top+(k-fitted)*faithfulHudSmall.height*.5f,fitted)
        }
        label("X$lives",18f,47f,first)
        label(labels,62f,90f,first)
        label(hero.maxBombs.toString(),103f,107.8f,first)
        label(hero.range.toString(),121f,136f,first)
        label("${hero.score}  $life  V${if (hero.speed > Original.BASE_SPEED) 2 else 1}",5f,136f,second)
        if (!g.roundConcluded && !g.paused) {
            val box = faithfulStageHudLayout?.menu ?: HudBox(w * .78f, gameH + h * .015f, w * .97f, gameH + h * .065f)
            referenceUi.action(c, box, "MENU")
            addButton(box.left, box.top, box.right, box.bottom, "", 0) { toggleMatchPause() }
        }
    }

    private fun drawDominationHud(c: Canvas, g: Game) {
        val w = width.toFloat()
        val topScale = scale * 0.72f
        val bottomBarTop = gameH - hudSmall.height * topScale * 3.2f - 8f
        val teamScores = IntArray(2)
        for (f in g.fighters) teamScores[f.team and 1] += f.dominationScore
        val tl = g.timeLeft
        val seconds = kotlin.math.ceil(tl).toInt().coerceAtLeast(0)
        val clock = if (tl < 0f) "--:--" else "%02d:%02d".format(seconds / 60, seconds % 60)

        // Timer box centrato in alto, come nel riferimento Symbian.
        val timerW = w * 0.23f
        val timerH = hudBig.height * topScale * 1.25f + 8f
        val timerLeft = (w - timerW) * 0.5f
        fill.color = Color.rgb(31, 108, 168)
        c.drawRect(timerLeft, 4f, timerLeft + timerW, 4f + timerH, fill)
        fill.color = Color.rgb(10, 36, 72)
        c.drawRect(timerLeft + 3f, 7f, timerLeft + timerW - 3f, 4f + timerH - 3f, fill)
        screenText(c, hudBig, clock, w * 0.5f, 7f, topScale * 0.9f, timerW - 8f)

        // Barra blu inferiore dell'HUD originale.
        fill.color = Color.rgb(0, 95, 176)
        c.drawRect(0f, bottomBarTop, w, gameH.toFloat(), fill)
        fill.color = Color.rgb(18, 72, 128)
        c.drawRect(0f, bottomBarTop, w, bottomBarTop + 2f, fill)

        val scoreTop = bottomBarTop + 4f
        val labelTop = scoreTop + hudBig.height * topScale * 0.9f
        val trophyTop = labelTop + hudSmall.height * topScale * 1.15f
        screenText(c, hudBig, teamScores[0].toString(), w * 0.12f, scoreTop, topScale * 0.9f, w * 0.17f)
        screenText(c, hudBig, teamScores[1].toString(), w * 0.88f, scoreTop, topScale * 0.9f, w * 0.17f)
        screenText(c, hudSmall, "TEAM 1", w * 0.12f, labelTop, topScale * 0.7f, w * 0.18f)
        screenText(c, hudSmall, "TEAM 2", w * 0.88f, labelTop, topScale * 0.7f, w * 0.18f)
        drawRoundTrophies(c, w * 0.12f, trophyTop, topScale * 0.32f, series.cupsFor(0))
        drawRoundTrophies(c, w * 0.88f, trophyTop, topScale * 0.32f, series.cupsFor(1))

        // Dati utili nella zona centrale, senza alterare troppo il layout originale.
        val neutral = g.spinners.count { it.owner == null }
        val owned0 = g.spinners.count { it.owner?.team == 0 }
        val owned1 = g.spinners.count { it.owner?.team == 1 }
        val center = "${owned0}-${owned1}${if (neutral > 0) "  N$neutral" else ""}"
        screenText(c, hudSmall, center, w * 0.5f, labelTop, topScale * 0.7f, w * 0.24f)
    }

    /** Original team HUD assets, positions from 0x10022e28..0x10022f5c.
     * Original x centres 30/162 in a 192px surface; map the visible 176px viewport by -8.
     * Android control strip retained below the arena. */
    private fun drawCtfHud(c: Canvas, g: Game) {
        val w = width.toFloat(); val k = scale
        val tl = g.timeLeft
        val seconds = kotlin.math.ceil(tl).toInt().coerceAtLeast(0)
        val clock = if (tl < 0f) "--:--" else "%02d:%02d".format(seconds / 60, seconds % 60)
        val timer = Rect((w/2-20*k).toInt(), 0, (w/2+20*k).toInt(), (12*k).toInt())
        hudTimerPanel.drawIn(c, 0, timer, pixel)
        screenText(c, hudBig, clock, w/2, k, k*.85f, 38*k)
        val bar = gameH - 16f*k
        fill.color = Color.rgb(0, 95, 176)
        c.drawRect(0f, bar, w, gameH.toFloat(), fill)
        for (team in 0..1) {
            val cx = (if (team == 0) 22f else 154f)*k
            hudTeamPanel.drawIn(c, 0, Rect((cx-20*k).toInt(),bar.toInt(),(cx+20*k).toInt(),(bar+8*k).toInt()),pixel)
            screenText(c, hudSmall, "TEAM ${team+1}", cx, bar, k*.8f, 40*k)
            val count = g.options.winsNeeded.coerceIn(1,5)
            val first = cx - (count-1)*4*k
            for (i in 0 until count) {
                val x = first + i*8*k
                hudCup.drawIn(c, if(i < series.cupsFor(team)) 1 else 0,
                    Rect((x-4*k).toInt(),(bar+8*k).toInt(),(x+4*k).toInt(),gameH),pixel)
            }
        }
    }

    /** Deathmatch HUD: layout based on Symbian reference (Player1/Bot1, signed
     * scores above panels, blue/gold cups). More than two players are distributed
     * in the same 176-pixel width, as an Android adaptation. */
    private fun drawDeathmatchHud(c: Canvas, g: Game) {
        val w = width.toFloat(); val k = scale
        val tl = g.timeLeft
        val seconds = kotlin.math.ceil(tl).toInt().coerceAtLeast(0)
        val clock = if (tl < 0f) "--:--" else "%02d:%02d".format(seconds / 60, seconds % 60)
        hudTimerPanel.drawIn(c, 0, Rect((w/2-20*k).toInt(), 0, (w/2+20*k).toInt(), (12*k).toInt()), pixel)
        screenText(c, hudSmall, clock, w/2, k, k, 38*k)
        val bar = gameH - 16f*k
        fill.color = Color.rgb(0, 101, 165)
        c.drawRect(0f, bar, w, gameH.toFloat(), fill)
        val n = g.fighters.size
        for ((i,f) in g.fighters.withIndex()) {
            val cx = (if (n == 1) 88f else 22f + 132f*i/(n-1))*k
            // Same native width as the original 40x8 panel; avoid overlap at four players.
            val label = if (f === g.human) "Player1" else "Bot${f.id}"
            hudTeamPanel.drawIn(c, 0, Rect((cx-20*k).toInt(),bar.toInt(),(cx+20*k).toInt(),(bar+8*k).toInt()), pixel)
            screenText(c, hudSmall, label, cx, bar-2*k, .85f*k, 39*k)
            screenText(c, hudSmall, f.deathmatchScore.toString(), cx, bar-13*k, k, 40*k)
            val count = g.options.winsNeeded.coerceIn(1,5)
            val first = cx-(count-1)*4*k
            for (j in 0 until count) {
                val x = first + j*8*k
                hudCup.drawIn(c, if (j < series.cupsFor(f.id)) 1 else 0,
                    Rect((x-4*k).toInt(),(bar+8*k).toInt(),(x+4*k).toInt(),gameH), pixel)
            }
        }
    }

    /** Native-coordinate inspired HUD; no original LMS screenshot yet. */
    private fun drawLmsHud(c: Canvas, g: Game) {
        val w = width.toFloat()
        val k = scale
        val tl = g.timeLeft
        val seconds = kotlin.math.ceil(tl).toInt().coerceAtLeast(0)
        val clock = if (tl < 0f) "--:--" else "%02d:%02d".format(seconds / 60, seconds % 60)
        val tw = w * .23f
        fill.color = Color.rgb(31, 108, 168)
        c.drawRect((w-tw)/2f, 0f, (w+tw)/2f, 12f*k, fill)
        screenText(c, hudBig, clock, w/2f, k, k*.65f, tw-2f*k)
        val bar = gameH - 20f*k
        fill.color = Color.rgb(0, 95, 176)
        c.drawRect(0f, bar, w, gameH.toFloat(), fill)
        val count = g.fighters.size
        for ((i, f) in g.fighters.withIndex()) {
            val colW = w/count
            val cx = (i+.5f)*colW
            val label = if (f === g.human) "P1" else "P${f.id+1}"
            screenText(c, hudSmall, label, cx, bar+k, k*.8f, colW*.9f)
            val state = if (f.alive) "1" else "0"
            screenText(c, hudBig, state, cx, bar-10f*k, k*.65f, colW*.8f)
            drawRoundTrophies(c, cx, bar+10f*k, k*.23f, series.cupsFor(f.id), g.options.winsNeeded, colW*.92f)
        }
    }

    private fun drawRoundTrophies(c: Canvas, cx: Float, top: Float, k: Float, won: Int, slots: Int = 5, maxWidth: Float = width*.23f) {
        val size = minOf((trophy.w * k).toInt(), ((maxWidth - (slots - 1)*2f)/slots).toInt()).coerceAtLeast(1)
        val gap = size + 2
        val start = cx - (slots * gap - 2) * 0.5f
        val base = ((t * 6).toInt()) % trophy.frames
        for (i in 0 until slots) {
            val l = (start + i * gap).toInt()
            val rect = Rect(l, top.toInt(), l + size, top.toInt() + size)
            val p = if (i < won) pixel else Paint(pixel).apply { alpha = 70 }
            trophy.drawIn(c, base, rect, p)
        }
    }

    private fun toggleMatchPause() {
        val g = game ?: return
        if (g.roundConcluded) return
        buttons.clear(); cancelGameplayTouch()
        arenaClock.reset()
        g.setPaused(!g.paused)
        if (g.paused) assets.pauseMusic() else assets.startMusic()
        assets.play("menu_select")
    }

    private fun leaveMatch() {
        resetJoystick(); game = null; buttons.clear()
        assets.play("menu_abort"); go(Screen.MAIN); assets.startMusic()
    }

    /** Dialogo di uscita originale (ARM 0x10023500): tre oggetti di testo,
     * font 1, centri (W/2,70), (80,100), (115,100); NO selezionato.
     * Il riquadro virtuale 176x208 viene centrato nell'area di gioco Android.
     * Adattamento touch: YES/NO confermano direttamente come i tocchi originali.
     */
    private fun drawPause(c: Canvas, font: OriginalBitmapText) {
        val k = min(width / 176f, gameH / 208f)
        if (k <= 0f) return
        val ox = (width - 176f * k) * .5f
        val oy = (gameH - 208f * k) * .5f
        fun px(x: Float) = ox + x * k
        fun py(y: Float) = oy + y * k
        fun caption(value: String, x: Float, y: Float, alpha: Int = 255) {
            font.draw(c, value, px(x), py(y - font.height / 2f), k,
                centered = true, alpha = alpha)
        }
        caption("EXIT GAME?", 88f, 70f)
        // Modalita' di disegno 3 per la voce non selezionata: attenuazione
        // approssimata; la modalita' 0 di NO usa il font a luminosita' piena.
        caption("YES", 80f, 100f, 96)
        caption("NO", 115f, 100f)
        // Hitbox non sovrapposte, leggermente ampliate per il touch moderno.
        addButton(px(48f), py(86f), px(97.5f), py(114f), "", 0) { leaveMatch() }
        addButton(px(97.5f), py(86f), px(145f), py(114f), "", 0) { toggleMatchPause() }
    }

    private fun drawControls(c: Canvas, g: Game) {
        val base = touchControls.stick
        val (x, y, r) = base
        val enabled = g.human.alive
        if (r <= 0f) return

        if (faithfulStageHudLayout != null && assets.usesFaithfulArcadeArt(g.level,g.mode)) {
            val art=assets.stageNormalBomb(g.level,g.mode)
            referenceUi.stick(c,base,joystick,enabled,assets.stageStatusStickCap)
            referenceUi.bomb(c,touchControls.bomb,art,(t*3).toInt(),enabled,1f-(t-lastActionTap)/.14f)
            drawDetonate(c,g)
            return
        }
        // Recessed gimbal, one directional indicator and a moving thumb cap.
        fill.color = Color.argb(if (enabled) 105 else 45, 0, 0, 0)
        c.drawCircle(x, y + r * .07f, r, fill)
        fill.color = if (enabled) Color.rgb(20, 36, 54) else Color.rgb(20, 28, 38)
        c.drawCircle(x, y, r, fill)
        fill.color = if (enabled) Color.rgb(10, 21, 34) else Color.rgb(10, 17, 26)
        c.drawCircle(x, y, r * .85f, fill)

        val ringR = r * .91f
        stickRing.set(x - ringR, y - ringR, x + ringR, y + ringR)
        stickStroke.strokeWidth = r * .043f
        stickStroke.color = Color.argb(if (enabled) 205 else 80, 84, 131, 157)
        c.drawArc(stickRing, 0f, 360f, false, stickStroke)
        if (enabled) joystick.direction?.let { direction ->
            stickStroke.strokeWidth = r * .075f
            stickStroke.color = Color.rgb(247, 194, 101)
            c.drawArc(stickRing, direction.ordinal * 90f - 108f, 36f, false, stickStroke)
        }

        val kx = x + if (enabled) joystick.knobX * r else 0f
        val ky = y + if (enabled) joystick.knobY * r else 0f
        val engaged = enabled && joystick.activePointer >= 0
        fill.color = Color.argb(if (enabled) 165 else 55, 1, 7, 15)
        c.drawCircle(kx, ky + r * .052f, r * .408f, fill)
        fill.color = if (engaged) Color.rgb(197, 151, 84) else Color.rgb(77, 110, 139)
        c.drawCircle(kx, ky, r * .405f, fill)
        fill.color = if (enabled) Color.rgb(34, 63, 86) else Color.rgb(29, 43, 56)
        c.drawCircle(kx, ky, r * .342f, fill)
        fill.color = Color.argb(if (enabled) 156 else 75, 111, 153, 174)
        c.drawArc(kx - r * .27f, ky - r * .27f, kx + r * .27f, ky + r * .27f,
            203f, 123f, false, fill)

        // Action controls remain independent of the stick pointer.
        val (bombX, bombY, bombR) = touchControls.bomb
        val s = (bombR * 1.6f).toInt()
        val placing = assets.stageNormalBomb(g.level, g.mode)
        placing.drawIn(c, (t * 3).toInt(),
            Rect((bombX - s / 2).toInt(), (bombY - s / 2).toInt(),
                (bombX + s / 2).toInt(), (bombY + s / 2).toInt()), pixel)
        drawDetonate(c, g)
    }

    private fun drawDetonate(c: Canvas, g: Game, skin: ArcadeHudArt? = null) {
        if (g.human.alive && g.human.remote) {
            val (_, bombY, bombR) = touchControls.bomb
            val left = width * .49f; val right = width * .72f
            val top = (bombY - bombR * 2.15f).coerceAtLeast(gameH + height * .08f)
            val bottom = top + bombR * .85f
            val box=HudBox(left,top,right,bottom)
            val native=skin == null && faithfulStageHudLayout != null && assets.usesFaithfulArcadeArt(g.level,g.mode)
            if(native) {
                val armed=g.bombs.any { it.owner===g.human && it.remote }
                referenceUi.action(c,box,"DETONATE",armed=armed,muted=!armed)
            } else skin?.detonate(c,box)
            addButton(left, top, right, bottom, if (skin == null && !native) "DETONATE" else "", Color.rgb(128, 55, 24)) {
                g.human.wantDetonate = true
            }
        }
    }

    private fun drawResult(c: Canvas, g: Game) {
        val w = width.toFloat()
        fill.color = Color.argb(170, 0, 0, 0)
        c.drawRect(0f, 0f, w, gameH.toFloat(), fill)
        val paintedTrophy = assets.stageResultTrophy(g)
        if (g.won) {
            val s = w * 0.25f
            (paintedTrophy ?: trophy).drawIn(c, ((t * 6).toInt()) % 4, Rect((w / 2 - s / 2).toInt(), (gameH * 0.12f).toInt(), (w / 2 + s / 2).toInt(), (gameH * 0.12f + s).toInt()), pixel)
        }
        val resultTitle = if (campaignJustCompleted) "ARCADE COMPLETE" else g.resultText
        screenText(c, matchHudBig(g), resultTitle, w / 2, gameH * 0.44f, scale * 0.7f, w * 0.92f)
        val seriesMode = g.mode == Mode.BATTLE
        val champion = if (seriesMode) series.champion(g.options.winsNeeded) else null
        if (seriesMode) {
            val ids = if (g.domination || g.ctf) listOf(0, 1) else g.fighters.map { it.id }
            val board = ids.joinToString("  ") { "${if (g.domination || g.ctf) "T" else "P"}${it+1} ${series.cupsFor(it)}" }
            screenText(c, hudSmall, board, w/2, gameH*.555f, scale*.6f, w*.92f)
            if (champion != null) screenText(c, hudSmall, if (champion == 0) "MATCH WON!" else "MATCH LOST", w/2, gameH*.60f, scale*.6f, w*.92f)
        } else if (g.mode == Mode.BATTLE && !g.ctf) {
            val board = g.fighters.sortedByDescending(g.battleScore).joinToString("  ") {
                "${if (it === g.human) "TU" else it.character.take(3).uppercase()} ${g.battleScore(it)}"
            }
            screenText(c, hudSmall, board, w / 2, gameH * 0.555f, scale * 0.6f, w * 0.92f)
        }
        val next = if (seriesMode) series.continuation(g.options.winsNeeded) else null
        val arcadeNext = if (seriesMode) null else arcadeProgress.continuation(levelIndex, g.won, campaignJustCompleted)
        val again = when {
            arcadeNext == ArcadeProgress.Continuation.NEXT_LEVEL -> "AVANTI"
            arcadeNext == ArcadeProgress.Continuation.LEVEL_SELECT -> "LEVELS"
            next == RoundSeries.Continuation.NEXT_ROUND -> "NEXT ROUND"
            next == RoundSeries.Continuation.REMATCH -> "RIVINCITA"
            else -> "RIPROVA"
        }
        // The Android adapter retains its full touch targets. Let the original
        // bitmap lettering read directly against the arena, like the pause menu.
        fun action(box: HudBox, label: String, primary: Boolean, color: Int, onTap: () -> Unit) {
            if (paintedTrophy != null) referenceUi.text(c, box, label, active = primary)
            addButton(box.left, box.top, box.right, box.bottom,
                if (paintedTrophy != null) "" else label, color, onTap)
        }
        action(HudBox(w * 0.15f, gameH * 0.65f, w * 0.85f, gameH * 0.77f),
            again, true, Color.rgb(200, 70, 20)) {
            when {
                game !== g || !g.finished -> Unit
                arcadeNext == ArcadeProgress.Continuation.NEXT_LEVEL -> { levelIndex++; startGame() }
                arcadeNext == ArcadeProgress.Continuation.LEVEL_SELECT -> {
                    game = null
                    levelIndex = arcadeProgress.suggestedIndex()
                    go(Screen.ARCADE_LEVELS)
                    assets.startMusic()
                }
                seriesMode -> if (series.advance(g.options.winsNeeded) != null) startGame()
                else -> startGame()
            }
        }
        action(HudBox(w * 0.25f, gameH * 0.81f, w * 0.75f, gameH * 0.91f),
            "MENU", false, Color.rgb(60, 60, 110)) {
            leaveMatch()
        }
    }

    // ---------------- bottoni ----------------
    private fun addButton(l: Float, tp: Float, r: Float, b: Float, label: String, color: Int, action: () -> Unit) {
        buttons += Button(RectF(l, tp, r, b), label, color, action)
    }

    private fun drawButtons(c: Canvas) {
        val font = game?.let(::matchHudSmall) ?: hudSmall
        for (b in buttons) {
            if (b.label.isEmpty()) continue
            fill.color = b.color
            c.drawRoundRect(b.rect, 14f, 14f, fill)
            val k = b.rect.height() * 0.5f / font.height
            screenText(c, font, b.label, b.rect.centerX(), b.rect.centerY() - font.height * k / 2f, k, b.rect.width() * 0.9f)
        }
    }

    // ---------------- input ----------------
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        synchronized(lock) {
            inputWindowFocused = hasWindowFocus
            if (!hasWindowFocus) cancelGameplayTouch()
        }
    }

    // Only a short queue lock on the UI thread. Preserve action edges and pointer
    // identities, but coalesce consecutive drags to the latest stick position.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!running || !hasWindowFocus()) return true
        synchronized(input) {
            if (e.actionMasked == MotionEvent.ACTION_MOVE &&
                input.peekLast()?.actionMasked == MotionEvent.ACTION_MOVE) input.removeLast().recycle()
            if (input.size >= 64) {
                while (input.isNotEmpty()) input.removeFirst().recycle()
                val cancel = MotionEvent.obtainNoHistory(e)
                cancel.action = MotionEvent.ACTION_CANCEL
                input.addLast(cancel)
            }
            input.addLast(MotionEvent.obtainNoHistory(e))
        }
        return true
    }

    private fun consumeTouches() {
        repeat(64) {
            val event = synchronized(input) { input.pollFirst() } ?: return
            timings.input(android.os.SystemClock.uptimeMillis()-event.eventTime)
            try { dispatchGameTouch(event) } finally { event.recycle() }
        }
    }

    private fun dispatchGameTouch(e: MotionEvent): Boolean {
        synchronized(lock) {
            if (!running || !inputWindowFocused) {
                cancelGameplayTouch()
                return true
            }
            if (e.actionMasked == MotionEvent.ACTION_DOWN) hasTouchGesture = true
            if (!hasTouchGesture) return true
            val g = game
            val canPlay = screen == Screen.PLAY && g != null && g.acceptsCommands && g.human.alive
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (e.actionMasked == MotionEvent.ACTION_DOWN) resetJoystick()
                    val idx = e.actionIndex
                    val x = e.getX(idx); val y = e.getY(idx)
                    // More fingers may operate concurrent live controls, never stale menu/pause buttons.
                    val btn = if (e.actionMasked == MotionEvent.ACTION_DOWN || canPlay)
                        buttons.lastOrNull { it.rect.contains(x, y) } else null
                    when {
                        btn != null -> btn.action()
                        canPlay && joystick.capture(e.getPointerId(idx), x, y, touchControls.stick) -> applyJoystick()
                        canPlay && touchControls.bomb.contains(x, y, TouchControls.BOMB_HIT_MARGIN) -> {
                            g?.human?.wantBomb = true
                            lastActionTap = t
                        }
                    }
                }
                MotionEvent.ACTION_MOVE -> if (joystick.activePointer >= 0) {
                    val idx = e.findPointerIndex(joystick.activePointer)
                    if (!canPlay || idx < 0) resetJoystick()
                    else if (joystick.move(e.getPointerId(idx), e.getX(idx), e.getY(idx), touchControls.stick)) {
                        applyJoystick()
                    }
                }
                MotionEvent.ACTION_POINTER_UP ->
                    if (joystick.release(e.getPointerId(e.actionIndex))) applyJoystick()
                MotionEvent.ACTION_UP -> {
                    hasTouchGesture = false
                    resetJoystick() // A completed fast action tap stays queued.
                }
                MotionEvent.ACTION_CANCEL -> cancelGameplayTouch()
            }
        }
        return true
    }

    private fun cancelGameplayTouch() {
        synchronized(input) {
            while (input.isNotEmpty()) input.removeFirst().recycle()
        }
        lastActionTap = Float.NEGATIVE_INFINITY
        hasTouchGesture = false
        resetJoystick()
        game?.cancelHumanInput()
    }

    private fun resetJoystick() {
        joystick.reset()
        game?.human?.steer(-1)
    }

    private fun applyJoystick() {
        val d = when (joystick.direction) {
            StickDirection.UP -> UP
            StickDirection.RIGHT -> RIGHT
            StickDirection.DOWN -> DOWN
            StickDirection.LEFT -> LEFT
            null -> -1
        }
        val x = joystick.knobX
        val y = joystick.knobY
        val secondary = when {
            d < 0 || min(kotlin.math.abs(x), kotlin.math.abs(y)) < .16f -> -1
            d == LEFT || d == RIGHT -> if (y < 0f) UP else DOWN
            else -> if (x < 0f) LEFT else RIGHT
        }
        game?.human?.steer(d, secondary)
    }

    /** Tasto indietro: partita/selezione -> menu principale -> titolo -> esci. */
    fun onBack(): Boolean = synchronized(lock) {
        when (screen) {
            Screen.PLAY -> {
                if (game?.finished == true) leaveMatch()
                else toggleMatchPause()
                true
            }
            Screen.SELECT, Screen.SETTINGS, Screen.CREDITS, Screen.HELP -> { assets.play("menu_abort"); go(Screen.MAIN); true }
            Screen.MODES -> { assets.play("menu_abort"); go(Screen.SELECT); true }
            Screen.OPTIONS -> { assets.play("menu_abort"); go(Screen.MODES); true }
            Screen.ARCADE_LEVELS -> { assets.play("menu_abort"); go(Screen.OPTIONS); true }
            Screen.SPLASH -> { go(Screen.MAIN); true }
            Screen.MAIN -> false
        }
    }

    companion object {
        private val HERO_STARS = listOf(67f to 33f, 56f to 12f)
        private val MODE_STARS = listOf(131f to 33f, 111f to 11f)
        const val VIEW_W = 176
        val CHARS = listOf("worker", "girl", "fatman", "skater")
        val DIFF = listOf("FACILE", "NORMALE", "DIFFICILE")
        /** Tempo di partita come nell'originale (impostazione 0x6D): 1, 2, 3 minuti o infinito. */
        val TIMES = intArrayOf(60, 120, 180, 0)   // 0 = infinito
        val WINS = intArrayOf(1, 3, 5)
        val SCORE_LIMITS = intArrayOf(5, 10, 15, 20)
        val BONUS_NAMES = listOf("POCHI", "NORMALI", "MOLTI")
        val REGROW_NAMES = listOf("VELOCI", "NORMALI", "LENTI")
    }
}
