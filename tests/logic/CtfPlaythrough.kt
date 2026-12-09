package it.pryder.explodearena

import kotlin.random.Random

/** Drives real player movement, bomb commands and match transitions on packaged CTF grids.
 * This is a JVM gameplay regression; it does not exercise Android touch, audio or pixels. */
internal fun checkCtfPlaythrough(mapId: Int, level: () -> Level): Int {
    // No AI combat or randomized drops in this route fixture.
    val noDrops = object : Random() {
        override fun nextBits(bitCount: Int): Int = (1 shl bitCount) - 1
    }
    val game = Game(Assets(level()), Mode.BATTLE, mapId, "worker", 0,
        MatchOptions(ctf = true, cpus = ArenaCatalog.maxCpus(mapId), timeLimit = 0, regrowLevel = 2),
        rnd = Random(mapId), bonusRandom = noDrops)
    game.fighters.filter { it.cpu }.forEach { it.thinkT = 1_000f; it.invulnerable = 1_000f }
    val player = game.human
    val w = game.level.gridW
    val h = game.level.gridH
    val home = game.bases.single { it.team == player.team }
    val away = game.bases.single { it.team != player.team }
    fun cell(x: Int, y: Int) = y * w + x
    fun here() = cell(player.cx, player.cy)
    fun center(base: Base) = cell(base.cx, base.cy)
    fun neighbors(pos: Int): List<Pair<Int, Int>> = (0..3).mapNotNull { d ->
        val x = pos % w + DX[d]
        val y = pos / w + DY[d]
        if (x in 0 until w && y in 0 until h) (cell(x, y) to d) else null
    }
    fun tick() {
        game.update(FixedArenaClock.STEP_SECONDS)
        check(player.alive) { "CTF map $mapId: scripted player died" }
    }

    // Advance one tile via the same queued direction that Android supplies.
    fun walk(from: Int, to: Int, firstTickPlacesBomb: Boolean = false) {
        check(here() == from && !player.moving)
        player.wantDir = neighbors(from).single { it.first == to }.second
        if (firstTickPlacesBomb) player.wantBomb = true
        tick()
        player.wantDir = -1
        repeat(20) { if (player.moving && !game.roundConcluded) tick() }
        // Delivery is registered on the nearest tile before the walking pose reaches its center.
        if (game.roundConcluded && to == center(home)) {
            check(cell(player.cellX, player.cellY) == to)
            return
        }
        check(here() == to && !player.moving) { "CTF map $mapId: did not move from $from to $to" }
    }

    fun reachable(from: Int): IntArray {
        val prev = IntArray(w * h) { -1 }
        val queue = ArrayDeque<Int>()
        prev[from] = from
        queue += from
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            for ((n, _) in neighbors(p)) {
                if (prev[n] >= 0 || !game.walkable(n % w, n / w)) continue
                prev[n] = p
                queue += n
            }
        }
        return prev
    }

    fun route(prev: IntArray, from: Int, to: Int): List<Int> {
        val reverse = mutableListOf<Int>()
        var p = to
        while (p != from) { reverse += p; p = prev[p]; check(p >= 0) }
        return reverse.asReversed()
    }

    fun go(steps: List<Int>, placeBomb: Boolean = false) {
        steps.forEachIndexed { i, next -> walk(here(), next, placeBomb && i == 0) }
    }

    // Use walls and bricks from the actual packaged map. Never remove a tile directly.
    fun traversableDistance(goal: Int): IntArray {
        val dist = IntArray(w * h) { Int.MAX_VALUE }
        val queue = ArrayDeque<Int>()
        dist[goal] = 0
        queue += goal
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            for ((n, _) in neighbors(p)) {
                if (dist[n] != Int.MAX_VALUE || game.level.cell(n % w, n / w) == Level.WALL) continue
                dist[n] = dist[p] + 1
                queue += n
            }
        }
        return dist
    }

    var detonations = 0
    fun reach(goal: Int) {
        val dist = traversableDistance(goal)
        repeat(80) {
            val start = here()
            val prev = reachable(start)
            if (prev[goal] >= 0) { go(route(prev, start, goal)); return }
            data class Clearing(val spot: Int, val brick: Int, val approach: List<Int>, val escape: List<Int>)
            val choices = mutableListOf<Clearing>()
            for (spot in prev.indices) {
                if (prev[spot] < 0) continue
                // This fixture declines all drops; player keeps the default one-tile blast.
                val adjacent = neighbors(spot).map { it.first }
                val blast = (adjacent + spot).toSet()
                val bricks = adjacent.filter { game.level.cell(it % w, it / w) == Level.BRICK }
                if (bricks.isEmpty()) continue
                val nearby = reachable(spot)
                val escape = nearby.indices.asSequence().filter { nearby[it] >= 0 && it !in blast }
                    .map { route(nearby, spot, it) }.minByOrNull { it.size } ?: continue
                if (escape.size > 4) continue
                val approach = route(prev, start, spot)
                for (brick in bricks) choices += Clearing(spot, brick, approach, escape)
            }
            val choice = choices.minWithOrNull(compareBy<Clearing> { dist[it.brick] }
                .thenBy { it.approach.size + it.escape.size }.thenBy { it.spot })
                ?: error("CTF map $mapId: no reachable brick with safe escape toward $goal")
            go(choice.approach)
            go(choice.escape, placeBomb = true)
            check(game.bombs.size == 1)
            repeat(80) { if (game.bombs.isNotEmpty() || game.flames.isNotEmpty()) tick() }
            check(game.bombs.isEmpty() && game.flames.isEmpty() && player.activeBombs == 0)
            check(game.level.cell(choice.brick % w, choice.brick / w) == Level.FREE)
            check(player.range == Original.INITIAL_RANGE)
            detonations++
        }
        error("CTF map $mapId: exceeded safe clearing budget")
    }

    reach(center(away))
    check(player.carrying === away && away.carrier === player && game.captures.sum() == 0)
    reach(center(home))
    check(game.roundConcluded && !game.acceptsCommands && game.captures[player.team] == 1)
    repeat(120) { tick() }
    check(game.finished && game.won && game.roundWinner == player.team)
    check(game.assets.playedSounds.count { it == "key_collect" } == 1)
    return detonations
}
