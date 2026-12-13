package it.pryder.explodearena

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

internal object VisualFixtureNoDrops : Random() {
    override fun nextBits(bitCount: Int): Int =
        if (bitCount == 0) 0 else -1 ushr (32 - bitCount)
}

internal object VisualFixtureLoot {
    // A fixed sleep cannot identify which state a slow SurfaceView has posted.
    // Arm after changing the simulation, latch before drawing, signal after post.
    @Volatile var frameRequest: CountDownLatch? = null
    @Volatile var manualFrames = false
    var selected: Random = VisualFixtureNoDrops
    var useStockStageArt = false
    @Volatile var disableFootDust = false
    @Volatile var disableActorResponse = false
    @Volatile var disableSteelResponse = false
    var useStockStageTwoOverlay = false
}

class Stage01VisualRun : Instrumentation() {
    private var routeLevel = 0
    private var rewards = false
    private var combat = false
    private var combined = false
    private var routeDelay = 0

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        routeLevel = when (arguments?.getString("scene")) {
            "stage02" -> 1
            "stage03" -> 2
            "stage04" -> 3
            "stage05" -> 4
            "stage06" -> 5
            "stage07" -> 6
            "stage08" -> 7
            "stage09" -> 8
            "stage10" -> 9
            "stage11" -> 10
            "stage12" -> 11
            "stage13" -> 12
            "stage14" -> 13
            "stage15" -> 14
            "stage16" -> 15
            "stage17" -> 16
            "stage18" -> 17
            else -> 0
        }
        combat = arguments?.getString("scene") == "combat"
        rewards = arguments?.getString("scene") == "rewards"
        combined = arguments?.getString("scene") == "combined"
        routeDelay = arguments?.getString("routeDelay")?.toIntOrNull() ?: 0
        VisualFixtureLoot.useStockStageArt = (combined || routeLevel > 0) && arguments?.getString("art") == "stock"
        VisualFixtureLoot.useStockStageTwoOverlay = routeLevel == 1 && arguments?.getString("art") == "terrain"
        start()
    }

    private fun Any.read(name: String): Any? =
        javaClass.getDeclaredField(name).let { it.isAccessible = true; it.get(this) }

    private fun Any.write(name: String, value: Any) {
        javaClass.getDeclaredField(name).let { it.isAccessible = true; it.set(this, value) }
    }

    override fun onStart() {
        try {
            val ctx = targetContext
            val rewardRolls = Stage01RewardRolls()
            VisualFixtureLoot.selected = if (rewards) rewardRolls else VisualFixtureNoDrops
            val activity = startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val view = activity.read("game") as GameView
            val lock = view.read("lock")!!
            // PixelCopy may succeed before the game window owns input. Wait for
            // its real lifecycle callbacks, never override the production gate.
            fun awaitInput() {
                val deadline = SystemClock.uptimeMillis() + 90000L
                var stable = 0
                while (stable < 2) {
                    var ready = false
                    runOnMainSync {
                        ready = view.hasWindowFocus() && view.holder.surface.isValid &&
                            view.width > 0 && view.height > 0 && view.read("running") == true &&
                            view.read("inputWindowFocused") == true &&
                            (view.read("touchControls") as TouchControls).bomb.radius > 0f
                    }
                    stable = if (ready) stable + 1 else 0
                    check(SystemClock.uptimeMillis() < deadline) {
                        "Window not ready: focus=${view.read("inputWindowFocused")} running=${view.read("running")} size=${view.width}x${view.height}"
                    }
                    if (stable < 2) SystemClock.sleep(180L)
                }
            }
            awaitInput()
            runOnMainSync {
                synchronized(lock) {
                    if (combat || combined || routeLevel > 0) view.write("aiSessionRandom", OriginalRandom(Stage01CombatDriver.SEED))
                    view.write("mode", Mode.ADVENTURE)
                    view.write("charIndex", 0)
                    view.write("color", 0)
                    view.write("levelIndex", routeLevel)
                    view.write("arenaLighting", true)
                    view.javaClass.getDeclaredMethod("startGame").let { it.isAccessible = true; it.invoke(view) }
                }
            }
            var game = view.read("game") as Game
            check(game.level.index == routeLevel)
            fun advance() {
                synchronized(lock) { game.update(FixedArenaClock.STEP_SECONDS) }
            }
            fun capture(name: String) {
                val displayed = CountDownLatch(1)
                synchronized(lock) {
                    VisualFixtureLoot.manualFrames = true
                    VisualFixtureLoot.frameRequest = displayed
                }
                check(displayed.await(90, TimeUnit.SECONDS)) { "No new posted frame for $name" }
                val done = CountDownLatch(1)
                check(view.width > 0 && view.height > 0)
                val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                var ok = false
                runOnMainSync {
                    PixelCopy.request(view, bmp, { status ->
                        ok = status == PixelCopy.SUCCESS
                        done.countDown()
                    }, Handler(Looper.getMainLooper()))
                }
                check(done.await(28, TimeUnit.SECONDS) && ok) { "No Android SurfaceView frame for $name" }
                ctx.openFileOutput("$name.png", 0).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
            if (routeLevel > 0) {
                val (enemyCount, gateCount) = when (routeLevel) {
                    1 -> 8 to 3
                    2 -> 20 to 4
                    3 -> 6 to 2
                    4 -> 11 to 3
                    5 -> 7 to 1
                    6 -> 2 to 2
                    7 -> 4 to 4
                    8 -> 6 to 3
                    9 -> 13 to 3
                    10 -> 4 to 3
                    11 -> 5 to 2
                    12 -> 7 to 4
                    13 -> 12 to 3
                    14 -> 4 to 3
                    15 -> 4 to 1
                    16 -> 4 to 2
                    17 -> 3 to 1
                    else -> error("No fixture contract for $routeLevel")
                }
                fun isOriginalSteelCell(bx: Int, by: Int): Boolean {
                    val layer = game.level.layers[when (routeLevel) { 11 -> 4; 12 -> 1; else -> 2 }]
                    val x = bx * 2 - layer.x / TileSet.TILE
                    val y = by * 2 - layer.y / TileSet.TILE
                    return layer.tileAt(x, y) == 1056 && layer.tileAt(x+1, y) == 1057 &&
                        layer.tileAt(x, y+1) == 1066 && layer.tileAt(x+1, y+1) == 1067
                }
                val states = linkedMapOf<String, Int>()
                fun shot(name: String) {
                    states[name] = listOf(game.human.x, game.human.y, game.human.alive, game.human.lives,
                        game.level.grid.contentHashCode(), game.aliens.map { listOf(it.x, it.y, it.alive) },
                        game.keyItems.map { it.taken }, game.doors.map { listOf(it.open, it.openT) },
                        game.bombs.map { listOf(it.x, it.y, it.timer) }, game.flames.map { listOf(it.cx, it.cy, it.t) },
                        game.finished, game.won).hashCode()
                    capture(name)
                }
                check(game.aliens.size == enemyCount)
                if (routeLevel == 4) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((4 to 1) to 3, (9 to 3) to 2, (11 to 1) to 6))
                if (routeLevel == 5) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((4 to 1) to 6, (9 to 3) to 1))
                if (routeLevel == 6) check(game.aliens.all { it.creatureType == 5 && it.creatureVariant == 1 })
                if (routeLevel == 7) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((5 to 1) to 3, (6 to 3) to 1))
                if (routeLevel == 8) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((5 to 1) to 4, (6 to 3) to 2))
                if (routeLevel == 9) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((5 to 1) to 9, (6 to 3) to 4))
                if (routeLevel == 10) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((4 to 1) to 2, (5 to 1) to 1, (10 to 1) to 1))
                if (routeLevel == 11) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((4 to 1) to 3, (6 to 3) to 2))
                if (routeLevel == 12) {
                    check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                        mapOf((4 to 1) to 5, (6 to 3) to 2))
                    val steel = (0 until game.level.gridH).sumOf { by ->
                        (0 until game.level.gridW).count { bx ->
                            game.level.cell(bx, by) == Level.BRICK && isOriginalSteelCell(bx, by)
                        }
                    }
                    check(steel == 43)
                    if (!VisualFixtureLoot.useStockStageArt) {
                        for (by in 0 until game.level.gridH) for (bx in 0 until game.level.gridW) {
                            if (game.level.cell(bx, by) == Level.BRICK)
                                check(game.level.isSteelBrick(bx, by) == isOriginalSteelCell(bx, by))
                        }
                    }
                }
                if (routeLevel == 13) check(game.aliens.groupingBy { it.creatureType to it.creatureVariant }.eachCount() ==
                    mapOf((4 to 1) to 10, (6 to 3) to 2))
                // Read the actual objects selected by Game, not the source PNGs.
                val original = VisualFixtureLoot.useStockStageArt || VisualFixtureLoot.useStockStageTwoOverlay
                if (routeLevel in 14..17) {
                    val background = game.read("background") as ArenaBackdrop
                    check(background.authored == !original)
                    val raster = background.read("raster") as Bitmap
                    val scale = raster.width / game.level.width
                    check(if (original) scale == 1 else scale == 6 || scale == 3)
                    check(raster.height == game.level.height * scale)
                    val runners = game.aliens.filter { it.creatureType == 8 }
                    check(runners.isNotEmpty())
                    for (runner in runners) {
                        val anim = game.assets.stageEnemyMovement(game.level, game.mode, runner, "enemy_8")
                        check(anim.frames == 32 && anim.w == 32 && anim.h == 36 && anim.ax == 16 && anim.ay == 18)
                        check(anim.bitmap.width == 1024 * (if (original) 1 else 4))
                    }
                }
                val density = if (original) 1 else 8
                val strips = game.read("flameAnims") as Map<*, *>
                check(strips.size == 7)
                for ((name, entry) in strips) {
                    val anim = entry as Anim
                    check(anim.frames == 14 && anim.bitmap.width == anim.frames * anim.w * density &&
                        anim.bitmap.height == anim.h * density) { "Wrong fire resolution for $name" }
                }
                val dust = game.read("smoke") as Anim
                val dustScale = if (original) 1 else 6
                check(dust.bitmap.width == dust.w * dust.frames * dustScale &&
                    dust.bitmap.height == dust.h * dustScale) { "Wrong break dust resolution" }
                val respawn = game.assets.stageRespawn(game.level, game.mode)
                val respawnScale = if (original) 1 else 4
                check(respawn.bitmap.width == respawn.w * respawn.frames * respawnScale &&
                    respawn.bitmap.height == respawn.h * respawnScale) { "Wrong respawn resolution" }
                shot("Spawn")
                fun tap(x: Float, y: Float) {
                    awaitInput()
                    val now = SystemClock.uptimeMillis()
                    runOnMainSync {
                        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                            val event = MotionEvent.obtain(now, now, action, x, y, 0)
                            try { view.onTouchEvent(event) } finally { event.recycle() }
                        }
                    }
                }
                val gameH = view.read("gameH") as Int
                val touch = TouchControls.forSurface(view.width.toFloat(),view.height.toFloat(),gameH.toFloat())
                tap(touch.bomb.x, touch.bomb.y)
                check(game.human.wantBomb) {
                    "Stage ${routeLevel+1} touch failed: focus=${view.read("inputWindowFocused")} " +
                    "ready=${game.acceptsCommands} alive=${game.human.alive} controls=${view.read("touchControls")} requested=$touch"
                }
                advance()
                check(game.bombs.any { it.owner === game.human })
                shot("Encounter")
                for (tick in 0 until 120) {
                    advance()
                    if (game.flames.isNotEmpty()) break
                }
                check(game.flames.isNotEmpty())
                shot("Blast")
                tap(view.width * .86f, gameH + view.height * .04f)
                check(game.paused) { "Stage ${routeLevel + 1} menu touch target did not pause the round" }

                if (routeLevel == 3) {
                    runOnMainSync {
                        synchronized(lock) {
                            view.write("aiSessionRandom", OriginalRandom(Stage01CombatDriver.SEED))
                            view.javaClass.getDeclaredMethod("startGame").let { it.isAccessible = true; it.invoke(view) }
                            game = view.read("game") as Game
                        }
                    }
                    // Repeat an actual simulation stride on the two original ground materials.
                    // Positions are controlled only for this capture, not the campaign route.
                    fun setCell(x: Int, y: Int, expectGround: Boolean) {
                        synchronized(lock) {
                            game.setPaused(false)
                            game.bombs.clear()
                            game.flames.clear()
                            game.aliens.clear()
                            val hero = game.human
                            check(hero.alive && game.level.cell(x,y) == Level.FREE &&
                                game.level.cell(x+1,y) == Level.FREE)
                            hero.cx=x; hero.cy=y; hero.tx=x; hero.ty=y
                            hero.x=x*16f+8f; hero.y=y*16f+8f
                            hero.moving=false; hero.wantDir=-1; hero.invulnerable=0f
                            check(game.level.isDustyFootContact(hero.x,hero.y+4f) ==
                                (expectGround && !VisualFixtureLoot.useStockStageArt))
                        }
                    }
                    fun stride() {
                        synchronized(lock) { game.human.startMove(RIGHT) }
                        repeat(4) { advance() }
                        check(game.human.visualMoving && game.human.alive)
                    }
                    setCell(6, 9, true)
                    repeat(16) { advance() }
                    check(game.visibleFootDustCount == 0)
                    stride()
                    check(game.visibleFootDustCount == if (VisualFixtureLoot.useStockStageArt) 0 else 1)
                    shot("Center")
                    VisualFixtureLoot.disableFootDust = true
                    try { shot("DustBase") } finally { VisualFixtureLoot.disableFootDust = false }
                    repeat(40) { advance() }
                    check(!game.human.visualMoving && game.visibleFootDustCount == 0)
                    setCell(16, 4, false)
                    stride()
                    check(game.visibleFootDustCount == 0)

                    check(game.level.cell(13, 9) == Level.FREE)
                    synchronized(lock) {
                        val hero = game.human
                        hero.cx=13; hero.cy=9; hero.tx=13; hero.ty=9
                        hero.x=216f; hero.y=152f; hero.moving=false; hero.wantDir=-1
                    }
                    advance()
                    val source = game.level.layers[6]
                    check(game.level.cell(13,8)==Level.BRICK && source.tileAt(26,16)==558 &&
                        source.tileAt(27,16)==559 && source.tileAt(26,17)==574 && source.tileAt(27,17)==575)
                    val expectedGrass = if (VisualFixtureLoot.useStockStageArt) 0 else 22
                    check((0 until game.level.gridH).sumOf { y ->
                        (0 until game.level.gridW).count { x -> game.level.meadowGrassContact(x,y) }
                    } == expectedGrass)
                    check(game.level.meadowGrassContact(13,8) == !VisualFixtureLoot.useStockStageArt)
                    shot("StoneBefore")
                    synchronized(lock) {
                        check(game.level.cell(13,7)==Level.FREE)
                        game.bombs += Bomb(13,7,null,1).apply { timer=.01f }
                    }
                    advance()
                    check(game.level.cell(13,8)==Level.FREE &&
                        game.flames.any { it.cx==13 && it.cy==8 })
                    // Preserve the 48-tick wait, inspecting the same blast twice.
                    repeat(4) { advance() }
                    shot("StonePeak")
                    repeat(10) { advance() }
                    shot("StoneDecay")
                    repeat(34) { advance() }
                    check(game.flames.isEmpty() && game.level.cell(13,8)==Level.FREE)
                    shot("StoneAfter")
                    synchronized(lock) {
                        val hero = game.human
                        check(game.level.cell(7,9)==Level.FREE && hero.alive)
                        hero.cx=7; hero.cy=9; hero.tx=7; hero.ty=9
                        hero.x=120f; hero.y=152f; hero.moving=false; hero.wantDir=-1
                    }
                    check(game.level.cell(5,8)==Level.BRICK && source.tileAt(10,16)==219 &&
                        source.tileAt(11,16)==220 && source.tileAt(10,17)==229 && source.tileAt(11,17)==230)
                    check(!game.level.meadowGrassContact(5,8))
                    shot("BlueBefore")
                    synchronized(lock) {
                        check(game.level.cell(5,9)==Level.FREE)
                        game.bombs += Bomb(5,9,null,1).apply { timer=.01f }
                    }
                    advance()
                    check(game.level.cell(5,8)==Level.FREE &&
                        game.flames.any { it.cx==5 && it.cy==8 })
                    repeat(48) { advance() }
                    check(game.flames.isEmpty() && game.level.cell(5,8)==Level.FREE)
                    shot("BlueAfter")
                }

                if (routeLevel == 13) {
                    // Controlled renderer encounter, distinct from the unmodified opening above.
                    // Real movable actors, original floor/walls and real explosion processing.
                    synchronized(lock) {
                        game.setPaused(false)
                        game.bombs.clear()
                        game.flames.clear()
                        val player = game.human
                        val crawler = game.aliens.first { it.creatureType == 4 && it.alive }
                        fun place(w: Walker, x: Int, y: Int) {
                            check(game.level.cell(x, y) == Level.FREE)
                            w.cx=x; w.cy=y; w.tx=x; w.ty=y; w.x=x*16f+8f; w.y=y*16f+8f
                            w.moving=false
                        }
                        place(player, 9, 29)
                        place(crawler, 8, 29)
                        player.invulnerable = 0f
                        player.startMove(DOWN)
                        crawler.startMove(UP)
                        check(game.level.cell(7,28) == Level.FREE)
                        game.bombs += Bomb(7,28,null,1).apply { timer = .01f }
                    }
                    advance()
                    check(game.human.alive && game.human.visualMoving &&
                        game.aliens.any { it.creatureType == 4 && it.alive && it.visualMoving &&
                            it.x in 134f..138f && it.y in 468f..473f } &&
                        game.flames.any { it.kind == "flame_center" && it.cx == 7 && it.cy == 28 })
                    shot("ActorLight")
                    VisualFixtureLoot.disableActorResponse = true
                    try { shot("ActorBase") } finally { VisualFixtureLoot.disableActorResponse = false }
                }

                // Independent route fixture isolates key/gate geometry from enemy deaths.
                runOnMainSync {
                    synchronized(lock) {
                        view.write("aiSessionRandom", OriginalRandom(Stage01CombatDriver.SEED))
                        view.javaClass.getDeclaredMethod("startGame").let { it.isAccessible = true; it.invoke(view) }
                        game = view.read("game") as Game
                        check(game.level.index == routeLevel && game.aliens.size == enemyCount)
                        game.aliens.clear()
                    }
                }
                awaitInput()
                repeat(55) { if (game.human.invulnerable > 0f) advance() }
                var landingCaptured = false
                var hallCaptured = false
                var centerCaptured = false
                var upperGateCaptured = false
                var steelCaptured = false
                fun advanceRoute() {
                    advance()
                    if (routeLevel == 2 && !landingCaptured && !game.roundConcluded &&
                        game.human.x >= 288 && game.human.y <= 96) {
                        landingCaptured = true
                        shot("Landing")
                    }
                    if (!centerCaptured && !game.roundConcluded &&
                        ((routeLevel == 4 && game.human.x in 160f..214f) ||
                            (routeLevel == 5 && game.human.x in 138f..190f) ||
                            (routeLevel == 6 && game.human.x in 145f..200f) ||
                            (routeLevel == 7 && game.human.y in 120f..168f) ||
                            (routeLevel == 8 && game.human.x in 128f..172f) ||
                            (routeLevel == 9 && game.human.y in 248f..295f) ||
                            (routeLevel == 10 && game.human.y in 65f..82f) ||
                            (routeLevel == 11 && game.human.y in 122f..137f) ||
                            (routeLevel == 12 && game.human.y < 111f && game.human.x in 154f..307f) ||
                            (routeLevel == 13 && game.human.y in 162f..205f))) {
                        centerCaptured = true
                        shot("Center")
                    }
                    if (routeLevel in 11..13 && !steelCaptured && game.human.alive &&
                        game.flames.any { it.kind == "flame_center" && it.t < .04f }) {
                        val field = ArenaLightField(game.level.width, game.level.height)
                        val sources = game.flames.filter { it.kind == "flame_center" }.map {
                            ArenaLightField.Light(it.cx*16+8f, it.cy*16+8f, 49, 70)
                        }
                        field.render(sources, receiveFaces = true) { bx, by -> game.level.cell(bx, by) != Level.FREE ||
                            game.doors.any { !it.open && it.cx == bx && it.cy == by } }
                        val visibleHit = (0 until game.level.gridH).any { by ->
                            (0 until game.level.gridW).any { bx ->
                                game.level.cell(bx, by) == Level.BRICK && isOriginalSteelCell(bx, by) && field.steelGrades(bx,by) != 0 &&
                                    kotlin.math.abs(game.human.x - (bx*16+8)) < 60f &&
                                    kotlin.math.abs(game.human.y - (by*16+8)) < 44f
                            }
                        }
                        if (visibleHit) {
                            steelCaptured = true
                            shot("Steel")
                            VisualFixtureLoot.disableSteelResponse = true
                            try { shot("SteelBase") } finally { VisualFixtureLoot.disableSteelResponse = false }
                        }
                    }
                    if (routeLevel == 9 && !upperGateCaptured && !game.roundConcluded &&
                        game.human.y < 46f && game.human.x in 30f..105f) {
                        upperGateCaptured = true
                        shot("Gate")
                    }
                    if (routeLevel == 3 && !hallCaptured && !game.roundConcluded &&
                        game.human.x in 45f..153f && game.human.y in 38f..163f) {
                        hallCaptured = true
                        shot("Gate")
                    }
                }
                val (steps, blasts) = driveArcadeCampaignLevel(routeLevel, game, ::advanceRoute) {
                    if (routeLevel !in setOf(3, 9) || it != StageRouteFrame.Gate)
                        shot(if (it == StageRouteFrame.Start) "RouteStart" else it.name)
                }
                val pickupCount = when (routeLevel) { 7, 16 -> 3; 8, 10 -> 2; else -> gateCount }
                check(game.keyItems.size == pickupCount && game.doors.size == gateCount)
                val taken = game.keyItems.filter { it.taken }
                val opened = game.doors.filter { it.open }
                if (routeLevel == 1) check(taken.size == gateCount && opened.size == gateCount)
                if (routeLevel == 2) check(landingCaptured && opened.all { door -> taken.any { it.key == door.key } })
                if (routeLevel == 3) check(hallCaptured && taken.size == 2 && opened.size == 2)
                if (routeLevel in 4..6) check(centerCaptured && taken.size == gateCount && opened.size == gateCount)
                if (routeLevel in 7..8) check(centerCaptured &&
                    opened.any { it.exit } && opened.none { it.key == 3 } &&
                    opened.all { door -> taken.any { it.key == door.key } })
                if (routeLevel == 9) check(centerCaptured && upperGateCaptured && taken.size == pickupCount && opened.size == gateCount)
                if (routeLevel == 10) check(centerCaptured && taken.map { it.key }.sorted() == listOf(1, 3) &&
                    opened.any { it.exit && it.key == 3 } && opened.any { !it.exit && it.key == 1 } &&
                    opened.all { door -> taken.any { it.key == door.key } })
                if (routeLevel == 11) check(centerCaptured && steelCaptured &&
                    taken.map { it.key }.sorted() == listOf(1, 2) && opened.size == 2)
                if (routeLevel == 12) check(centerCaptured && steelCaptured &&
                    taken.map { it.key }.toSet() == setOf(1, 2, 3) && opened.size == gateCount &&
                    opened.any { it.exit && it.key == 2 } &&
                    opened.all { door -> taken.any { it.key == door.key } })
                if (routeLevel == 13) check(centerCaptured && steelCaptured &&
                    taken.map { it.key }.sorted() == listOf(1, 2, 3) && opened.size == 3)
                if (routeLevel in 14..17) check(opened.any { it.exit } &&
                    opened.all { door -> taken.any { it.key == door.key } })
                val label = (routeLevel + 1).toString().padStart(2, '0')
                finish(Activity.RESULT_OK, Bundle().apply {
                    putString("stream", "STAGE${label}_PASS $enemyCount enemies at encounter; Android bomb and menu taps; isolated route $steps tiles, $blasts blasts, ${taken.size} of $pickupCount pickups, ${opened.size} of $gateCount gates; $states")
                })
                return
            }
            if (rewards) {
                synchronized(lock) { game.aliens.clear() }
                fun tapDetonate() {
                    val (w, h) = view.width.toFloat() to view.height.toFloat()
                    val gameH = (view.read("gameH") as Int).toFloat()
                    val b = TouchControls.forSurface(w, h, gameH).bomb
                    val y = (b.y - b.radius * 2.15f).coerceAtLeast(gameH + h * .08f) + b.radius * .42f
                    val now = SystemClock.uptimeMillis()
                    runOnMainSync {
                        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                            val ev = MotionEvent.obtain(now, now, action, w * .605f, y, 0)
                            try { view.onTouchEvent(ev) } finally { ev.recycle() }
                        }
                    }
                    check(game.human.wantDetonate)
                }
                Stage01RewardDriver.drive(game, rewardRolls, ::advance, ::tapDetonate) { capture(it.name) }
                finish(Activity.RESULT_OK, Bundle().apply {
                    putString("stream", "STAGE01_REWARDS_PASS LIFE 4→5, 6 real drops, remote slides with marker, Android detonate tap")
                })
                return
            }
            if (combined) {
                val states = linkedMapOf<String, Int>()
                fun shot(name: String) {
                    val human = game.human
                    val state = listOf(human.x, human.y, human.lives, human.alive, human.keys.toList(),
                        game.level.grid.contentHashCode(), game.aliens.map { listOf(it.x, it.y, it.alive) },
                        game.keyItems.map { it.taken }, game.doors.map { listOf(it.open, it.openT) },
                        game.bombs.map { listOf(it.x, it.y, it.timer) }, game.flames.map { listOf(it.cx, it.cy, it.t) },
                        game.effects.map { listOf(it.x, it.y, it.frame) }, game.finished, game.won).hashCode()
                    states[name] = state
                    capture(name)
                }
                shot("Start")
                Stage01CombatDriver.drive(game, ::advance) { shot(it.name) }
                repeat(routeDelay) { advance() }
                check(game.human.alive && game.human.lives == 4)
                val (steps, blasts) = driveStage01RouteWithEnemies(game, ::advance) {
                    if (it != StageRouteFrame.Start) shot(it.name)
                }
                check(game.won && game.keyItems.all { it.taken } && game.doors.all { it.open })
                finish(Activity.RESULT_OK, Bundle().apply {
                    putString("stream", "STAGE01_COMBINED_PASS $steps tiles, $blasts route blasts, $states")
                })
                return
            }
            if (combat) {
                val trace = Stage01CombatDriver.drive(game, ::advance) { capture(it.name) }
                finish(Activity.RESULT_OK, Bundle().apply {
                    putString("stream", "STAGE01_COMBAT_PASS 4 crawlers, fuse ${trace.naturalFuseTicks} ticks after retreat, lives ${trace.startLives} to ${game.human.lives}")
                })
                return
            }
            synchronized(lock) { game.aliens.clear() }
            repeat(55) { if (game.human.invulnerable > 0f) advance() }
            check(game.human.invulnerable <= 0f)
            val events = mutableListOf<StageRouteFrame>()
            val (steps, blasts) = driveArcadeCampaignLevel(0, game, ::advance) { frame ->
                capture(frame.name)
                events += frame
            }
            check(events == StageRouteFrame.entries.toList()) { "Unexpected checkpoint order: $events" }
            check(game.keyItems.all { it.taken } && game.doors.all { it.open })
            finish(Activity.RESULT_OK, Bundle().apply {
                putString("stream", "STAGE01_VISUAL_ROUTE_PASS $steps tiles, $blasts real blasts, $events")
            })
        } catch (e: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", android.util.Log.getStackTraceString(e))
            })
        }
    }
}
