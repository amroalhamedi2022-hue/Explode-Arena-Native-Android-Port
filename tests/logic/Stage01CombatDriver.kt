package it.pryder.explodearena

/** Test-only Stage 1 encounter. No actor, timer, collision, life or effect is injected. */
internal object Stage01CombatDriver {
    enum class Frame { Fuse, Blast, Defeat, After, KO, Respawn }
    const val SEED = 2
    private const val TARGET_X = 8
    private const val TARGET_Y = 13
    private const val START_WAIT = 14
    data class Trace(val startLives: Int, val naturalFuseTicks: Int)
    fun drive(game: Game, advance: () -> Unit = { game.update(FixedArenaClock.STEP_SECONDS) },
              capture: (Frame) -> Unit = {}): Trace {
        check(game.mode == Mode.ADVENTURE && game.aliens.size == 4)
        check(game.aliens.all { it.creatureType == 4 && it.creatureVariant == 1 })
        val hero = game.human
        val startLives = hero.lives
        val spawn = hero.cx to hero.cy
        fun tick() { advance() }
        fun waitFor(n: Int, name: String, done: () -> Boolean) {
            repeat(n) { if (done()) return; tick() }
            check(done()) { "No $name in $n ticks" }
        }
        fun move(d: Int, plant: Boolean = false) {
            check(hero.alive && !hero.moving)
            val x = hero.cx + DX[d]
            val y = hero.cy + DY[d]
            hero.wantDir = d; hero.wantBomb = plant
            tick()
            hero.wantDir = -1
            waitFor(22, "tile $x,$y") { !hero.moving || !hero.alive }
            check(hero.alive && hero.lives == startLives && hero.cx == x && hero.cy == y) { "Cannot walk to $x,$y" }
        }
        fun paths(start: Pair<Int,Int>): Map<Pair<Int,Int>,List<Int>> {
            val queue = ArrayDeque<Pair<Int,Int>>()
            val routes = mutableMapOf(start to emptyList<Int>())
            queue += start
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst()
                for (d in 0..3) {
                    val n = p.first + DX[d] to p.second + DY[d]
                    if (n in routes || !game.walkable(n.first,n.second)) continue
                    routes[n] = routes.getValue(p) + d
                    queue += n
                }
            }
            return routes
        }
        val focus = TARGET_X to TARGET_Y
        val travel = paths(spawn).getValue(focus)
        val retreat = paths(focus).entries.first { (p,route) ->
            route.size == 2 && (p.first != focus.first && p.second != focus.second ||
                kotlin.math.abs(p.first-focus.first) + kotlin.math.abs(p.second-focus.second) > hero.range)
        }.value
        repeat(START_WAIT) { tick(); check(hero.alive) }
        travel.forEach { move(it) }
        retreat.forEachIndexed { i, d -> move(d, plant = i == 0) }
        val bomb = game.bombs.single()
        check(bomb.cx == TARGET_X && bomb.cy == TARGET_Y && bomb.owner === hero && bomb.timer > 0f)
        check(game.aliens.size == 4)
        capture(Frame.Fuse)
        var ticks = 0
        waitFor(50,"natural detonation") { if (ticks++ > 0) check(hero.alive); bomb !in game.bombs }
        check(game.flames.any { it.kind == "flame_center" && it.cx == TARGET_X && it.cy == TARGET_Y })
        capture(Frame.Blast)
        waitFor(5,"crawler defeat") { game.aliens.size == 3 }
        check(hero.lives == startLives && hero.alive)
        val puff = game.effects.single { it.anim.frames == 13 }
        waitFor(5,"visible defeat frame") { puff.frame >= 2 }
        capture(Frame.Defeat)
        waitFor(45,"naturally cleared effect") { puff !in game.effects && game.flames.isEmpty() }
        capture(Frame.After)
        waitFor(85,"end of any spawn protection") { hero.invulnerable <= 0f }
        check(hero.alive)
        hero.wantBomb = true
        tick()
        val second = game.bombs.single()
        check(second.cx == hero.cx && second.cy == hero.cy)
        waitFor(52,"player knockout") { !hero.alive }
        check(hero.lives == startLives - 1)
        capture(Frame.KO)
        waitFor(75,"natural respawn") { hero.alive }
        check(hero.cx to hero.cy == spawn)
        val effect = game.effects.single { it.anim.frames == 15 }
        check(effect.frame == 0 && effect.x == hero.x && effect.y == hero.y)
        waitFor(20,"visible respawn ring") { effect.frame >= 7 }
        check(effect.frame == 7)
        capture(Frame.Respawn)
        waitFor(35,"respawn cleanup") { effect !in game.effects }
        return Trace(startLives,ticks-1)
    }
}


// Retry only after an actual death and normal respawn, with no map/actor edits.
internal fun driveStage01RouteWithEnemies(game: Game, advance: () -> Unit,
    onFrame: (StageRouteFrame) -> Unit = {}): Pair<Int, Int> {
    val seen = mutableSetOf<StageRouteFrame>()
    repeat(4) { attempt ->
        try {
            return driveArcadeCampaignLevel(0, game, advance, resumeRoute = attempt > 0) {
                if (seen.add(it)) onFrame(it)
            }
        } catch (loss: StageRouteLifeLost) {
            game.human.wantDir = -1
            check(game.human.lives > 0) { loss.message ?: "Stage 1 run out of lives" }
            repeat(200) { if (!game.human.alive || game.bombs.isNotEmpty() || game.flames.isNotEmpty()) advance() }
            check(game.human.alive && !game.human.moving && game.bombs.isEmpty() && game.flames.isEmpty())
        }
    }
    error("Stage 1 combat route exhausted its remaining attempts")
}
