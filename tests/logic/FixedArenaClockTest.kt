package it.pryder.explodearena

private data class RenderScheduleTrace(
    val firstExplosion: Int, val firstDamage: Int, val x: Float, val y: Float,
    val clock: Float, val visual: Float, val cues: List<String>,
)

internal fun testFixedArenaClock() {
    val clock = FixedArenaClock()
    val tick = FixedArenaClock.STEP_NANOS
    check(clock.consume(tick-1,true)==0 && clock.consume(1,true)==1)
    check(clock.consume(tick/2,true)==0 && clock.consume(200*tick,false)==0)
    check(clock.consume(tick/2,true)==0 && clock.consume(tick/2,true)==1)
    check(clock.consume(Long.MAX_VALUE,true)==8 && clock.consume(0,true)==0)
    check(clock.consume(-1,true)==0)
    clock.consume(tick/3,true); clock.reset(); check(clock.consume(tick-tick/3,true)==0)
    println("PASS 32 Hz clock bounds catch-up, drops pause time and retains sub-tick remainder")

    fun trace(schedule: List<Long>): RenderScheduleTrace {
        val assets = Assets(Level(listOf(Obj(63,40,40),Obj(69,120,120,exit=true))))
        val arena = Game(assets, Mode.ADVENTURE, 0, "worker", 0)
        val driver = FixedArenaClock()
        var updates = 0
        var exploded = -1
        var damaged = -1
        for (interval in schedule) repeat(driver.consume(interval,true)) {
            updates++
            if (updates==1) { arena.human.invulnerable=0f; arena.human.wantBomb=true }
            if (updates==49) arena.human.wantDir=RIGHT
            arena.update(FixedArenaClock.STEP_SECONDS)
            if (exploded<0 && "bomb_explode2" in assets.playedSounds) exploded=updates
            if (damaged<0 && !arena.human.alive) damaged=updates
        }
        check(updates==96)
        return RenderScheduleTrace(exploded,damaged,arena.human.x,arena.human.y,arena.time,
            arena.human.visualT,assets.playedSounds.toList())
    }
    fun frames(hz: Int) = List(hz*3) { i ->
        ((i+1)*1_000_000_000L)/hz - (i*1_000_000_000L)/hz
    }
    val reference = trace(frames(60))
    check(reference.firstExplosion==45 && reference.firstDamage==45)
    check(trace(frames(30))==reference && trace(frames(90))==reference && trace(frames(120))==reference)
    val uneven = List(16) { listOf(1L,2*tick-1,3*tick) }.flatten() + List(16) { tick }
    check(trace(uneven)==reference)
    println("PASS bomb fuse, damage, movement clock and cues agree at 30/60/90/120 Hz and uneven rendering")
}
