package it.pryder.explodearena

import android.graphics.Canvas
import android.graphics.Paint

internal fun testPerformanceContracts() {
    val stats = FrameWindow()
    stats.posted(1L,1L)
    stats.input(7)
    repeat(499) { check(stats.posted((it+1)*10_000_000L+1L,(it+1)*10_000_000L-2_999_999L) == null) }
    val report = checkNotNull(stats.posted(5_000_000_001L,4_997_000_001L))
    check(report == "postsPerSec=100 intervalP95ms=10 loopP95ms=3 over33ms=0 touchQueueP95ms=7 events=1")
    fun arena() = Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)),gridW=11,gridH=11)),Mode.ADVENTURE,0,"worker",0)
    val dt = FixedArenaClock.STEP_SECONDS
    fun Game.take(type: String, letter: Int = -1) {
        bonuses += Bonus(2,2,type,letter).also { it.hidden = 0f }
        val canvas = Canvas()
        draw(canvas,Paint())
        check(canvas.spriteSamples.any { it.name == "pickup/$type" && it.frame == letter.coerceAtLeast(0) })
        update(dt)
    }
    for (id in 0..15) {
        val g = arena()
        val h = g.human
        val range = h.range
        val count = h.maxBombs
        g.take(Original.bonusType(id)!!, if (id>=12) id-12 else -1)
        check(when (id) {
            0 -> h.range == range+1
            1 -> h.maxBombs == count+1
            2 -> h.remote
            3 -> h.kick
            4 -> h.speed == 80f
            10 -> h.range == range+20
            in 12..15 -> h.letters[id-12]
            else -> h.temporary == listOf("reverse","slow","autobomb","fast","pierce","","ghost")[id-5]
        }) { "Reward record $id" }
    }
    val boosted = arena()
    boosted.take("speed")
    boosted.take("slow")
    check(boosted.human.speed == 48f)
    boosted.human.clearTemporary()
    check(boosted.human.speed == 80f)
    println("PASS 16 reward records, rendered selections, effects and speed recovery")
    for (cancel in listOf(false,true)) {
        val g = arena()
        g.human.steer(RIGHT)
        g.human.steer(-1)
        if (cancel) g.cancelHumanInput()
        repeat(12) { g.update(dt) }
        check(g.human.x == if (cancel) 40f else 56f)
    }
    val wall = arena()
    wall.level.setCell(3,2,Level.WALL)
    wall.human.steer(RIGHT,DOWN)
    wall.update(dt)
    check(wall.human.x == 40f && wall.human.y == 42f)
    println("PASS quick tap, cancel and wall slide")
    for (hz in listOf(30,60,90,120)) {
        val clock = FixedArenaClock()
        val speeds = listOf(64f,80f,22.375f,22.375f,35.125f,38.375f,41.5f,32f,16f,16f)
        val actors = speeds.indices.map { Walker(2,2,when(it) {
            0 -> Original.BASE_SPEED
            1 -> boosted.human.speed
            else -> OriginalCharacterMotion.enemySpeed(it+2)
        }) }
        repeat(hz*4) { frame ->
            val elapsed = (frame+1)*1000000000L/hz - frame*1000000000L/hz
            repeat(clock.consume(elapsed,true)) {
                for (actor in actors) {
                    actor.beginStep()
                    var left = dt
                    while (left > 0f) {
                        if (!actor.moving) actor.startMove(RIGHT)
                        left = actor.advance(left)
                    }
                }
            }
        }
        actors.forEachIndexed { index, a ->
            check(kotlin.math.abs(a.x-40f-4*speeds[index]) < .01f) { "$hz Hz, actor $index at ${a.x}" }
        }
    }
    println("PASS four-second travel, base and boosted player + eight enemy speeds at 30/60/90/120 Hz")
}
