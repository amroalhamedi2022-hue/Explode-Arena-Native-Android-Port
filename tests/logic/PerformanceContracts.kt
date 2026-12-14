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
    val residue = BlastResidue()
    repeat(64) { residue.ignite(it,1) }
    check(residue.marks.size == 16 && residue.marks.all { it.age == 0f })
    residue.advance(1f)
    residue.ignite(63,1)
    check(residue.marks.count { it.age == 0f } == 1)
    residue.advance(BlastResidue.LIFE)
    check(residue.marks.none { it.age < BlastResidue.LIFE })
    val detonation = arena()
    detonation.human.invulnerable = 15f
    detonation.placeBomb(detonation.human)
    detonation.bombs.single().timer = 0f
    detonation.update(dt)
    val scorch = detonation.residue.marks.single { it.age == 0f }
    check(scorch.x == 40f && scorch.y == 40f)
    detonation.setPaused(true)
    repeat(16) { detonation.update(dt) }
    check(scorch.age == 0f)
    detonation.setPaused(false)
    repeat(32) { detonation.update(dt) }
    check(detonation.flames.isEmpty() && scorch.age == 1f)
    println("PASS bounded residue follows detonation and pause, persists after fire without damage")
    val pixels = intArrayOf(0x80bc171f.toInt(),0xff118999.toInt(),0xffc89564.toInt(),0xff181818.toInt(),0)
    val copy = pixels.clone()
    PaintedCostume.cast(pixels,IntArray(16){0xff548cdb.toInt()})
    check(pixels[0]!=copy[0] && pixels[1]!=copy[1])
    for (i in pixels.indices) check(pixels[i] ushr 24 == copy[i] ushr 24)
    for (i in 2..4) check(pixels[i] == copy[i])
    for (actor in listOf("worker","girl","fatman","skater")) {
        for (dir in 0..3) {
            val expected = intArrayOf(3,0,1,2)[dir]
            val idle = OriginalCharacterMotion.movement(actor,dir,false)
            val move = OriginalCharacterMotion.movement(actor,dir,true)
            check(idle.frames.all { it/8 == expected })
            check(move.frames.all { it/8 == if (actor=="girl" || actor=="fatman") 0 else expected })
        }
    }
    println("PASS rendered pose registration for four directions and four heroes, dye channels and alpha")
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
    for (id in listOf(5,6,7,8,9,11)) {
        val g = arena()
        val type = Original.bonusType(id)!!
        g.take(type)
        val h = g.human
        check(g.rewardIcon(type).name == "pickup/$type")
        check(h.remainingEffect == 1f)
        val ticks = if (id == 5) 120 else 180
        h.invulnerable = 100f
        repeat(ticks/2) { g.update(dt) }
        check(h.remainingEffect == .5f)
        repeat(ticks/2) { g.update(dt) }
        check(h.remainingEffect == 0f && h.temporary == null)
    }
    println("PASS six temporary reward rings follow real effect onset, halfway and expiration")
    val boosted = arena()
    boosted.take("speed")
    boosted.take("slow")
    check(boosted.human.speed == 48f && boosted.human.hasSpeedPickup)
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
    val random = java.util.Random(3021)
    val w = 25
    val h = 21
    val n = w*h
    val search = OriginalAi.Search(n)
    var sum = 0
    repeat(240) { case ->
        val flags = IntArray(n) { if (random.nextInt(5)==0) 1 shl random.nextInt(6) else 0 }
        val blocked = BooleanArray(n) { random.nextInt(8)==0 }
        val goals = IntArray(intArrayOf(1,2,8,64)[case%4]) { random.nextInt(n) }
        val source = random.nextInt(n)
        if (goals.size > 1) {
            search.distances(w,goals)
            for (i in 0 until n) {
                val expected = goals.minOf { kotlin.math.abs(it%w-i%w) + kotlin.math.abs(it/w-i/w) }
                check(search.heuristic[i] == 5*expected)
            }
        }
        sum += OriginalAi.firstStep(w,h,flags,blocked,source,goals,0x21,2,case%5,case%7==0,search)
    }
    check(sum == 370) // 1cbe2e4, recorded before changing the search workspace
    println("PASS exact multi-target distances and 240 searches with reused storage")
    println("PASS four-second travel, base and boosted player + eight enemy speeds at 30/60/90/120 Hz")
}
