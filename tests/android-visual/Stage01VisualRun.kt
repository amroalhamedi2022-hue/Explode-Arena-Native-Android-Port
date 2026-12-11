package it.pryder.explodearena

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

internal object VisualFixtureNoDrops : Random() {
    override fun nextBits(bitCount: Int): Int =
        if (bitCount == 0) 0 else -1 ushr (32 - bitCount)
}

class Stage01VisualRun : Instrumentation() {
    private var combat = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        combat = arguments?.getString("scene") == "combat"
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
            val activity = startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val view = activity.read("game") as GameView
            val lock = view.read("lock")!!
            runOnMainSync {
                synchronized(lock) {
                    if (combat) view.write("aiSessionRandom", OriginalRandom(Stage01CombatDriver.SEED))
                    view.write("mode", Mode.ADVENTURE)
                    view.write("charIndex", 0)
                    view.write("color", 0)
                    view.write("levelIndex", 0)
                    view.write("arenaLighting", true)
                    view.javaClass.getDeclaredMethod("startGame").let { it.isAccessible = true; it.invoke(view) }
                }
            }
            val game = view.read("game") as Game
            check(game.level.index == 0)
            fun advance() {
                synchronized(lock) { game.update(FixedArenaClock.STEP_SECONDS) }
            }
            fun capture(name: String) {
                Thread.sleep(3000)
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
