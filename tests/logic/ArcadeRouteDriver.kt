package it.pryder.explodearena

import java.util.PriorityQueue
import kotlin.math.abs

internal class StageRouteLifeLost(message: String) : IllegalStateException(message)

internal enum class StageRouteFrame { Start, Key, Gate, Finish }

/** Uses production level, direction input, bomb placement, and fixed simulation ticks.
 * The caller owns test-fixture isolation, synchronization and frame capture. */
internal fun driveArcadeCampaignLevel(
    mapId: Int,
    game: Game,
    advance: () -> Unit = { game.update(FixedArenaClock.STEP_SECONDS) },
    resumeRoute: Boolean = false,
    onFrame: ((StageRouteFrame) -> Unit)? = null,
): Pair<Int, Int> {
    val level = game.level
    val player = game.human
    val w = level.gridW
    val h = level.gridH
    val area = w * h
    fun cell(x: Int, y: Int) = y * w + x
    fun pos() = cell(player.cx, player.cy)
    val exit = game.doors.single { it.exit }
    val exitCell = cell(exit.cx, exit.cy)
    val gates = game.doors.associateBy { cell(it.cx, it.cy) }
    check(!exit.open && (resumeRoute || player.keys.isEmpty()))
    fun around(p: Int) = (0..3).mapNotNull { d ->
        val x = p % w + DX[d]
        val y = p / w + DY[d]
        if (x in 0 until w && y in 0 until h) cell(x, y) to d else null
    }
    val reported = mutableSetOf<StageRouteFrame>()
    fun report(frame: StageRouteFrame) {
        val callback = onFrame ?: return
        if (reported.add(frame)) callback(frame)
    }
    report(StageRouteFrame.Start)
    fun tick() {
        advance()
        if (!game.roundConcluded) {
            if (game.doors.any { !it.exit && it.open && it.openT >= .25f })
                report(StageRouteFrame.Gate)
        }
        if (!player.alive) throw StageRouteLifeLost("Arcade $mapId: route lost a life at ${pos()}")
    }

    var walked = 0
    fun move(to: Int, placeBomb: Boolean = false) {
        check(!player.moving && !game.roundConcluded)
        if (game.keyItems.any { !it.taken && cell(it.cx,it.cy) == to && level.grid[to] == Level.FREE })
            report(StageRouteFrame.Key)
        player.wantDir = around(pos()).single { it.first == to }.second
        player.wantBomb = placeBomb
        tick()
        player.wantDir = -1
        repeat(20) { if (player.moving && !game.roundConcluded) tick() }
        check(pos() == to && !player.moving) { "Arcade $mapId: tile $to was not reached from input" }
        walked++
    }

    fun paths(start: Int, openable: Boolean): IntArray {
        val prev = IntArray(area) { -1 }
        val queue = ArrayDeque<Int>()
        queue += start
        prev[start] = start
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            for ((n, _) in around(p)) {
                if (prev[n] >= 0 || level.grid[n] != Level.FREE) continue
                val gate = gates[n]
                if (gate != null && !gate.open && (!openable || gate.key !in player.keys)) continue
                if (n == exitCell) continue // A detour may not end the objective before its final leg.
                prev[n] = p
                queue += n
            }
        }
        return prev
    }

    fun chain(prev: IntArray, start: Int, end: Int): List<Int> {
        val out = mutableListOf<Int>()
        var p = end
        while (p != start) { out += p; p = prev[p]; check(p >= 0) }
        return out.asReversed()
    }

    /** Plan through soft tiles, accounting for keys that the actual walk would collect. */
    fun plannedRoute(): List<Int> {
        val keyIds = (game.keyItems.map { it.key } + game.doors.map { it.key }).distinct()
        val keyBits = keyIds.withIndex().associate { it.value to (1 shl it.index) }
        val keyAt = IntArray(area)
        for (k in game.keyItems.filter { !it.taken }) keyAt[cell(k.cx, k.cy)] =
            keyAt[cell(k.cx, k.cy)] or keyBits.getValue(k.key)
        val carried = player.keys.fold(0) { mask, key -> mask or keyBits.getValue(key) }
        val start = carried * area + pos()
        val prev = IntArray(area shl keyIds.size) { -1 }
        val cost = IntArray(prev.size) { Int.MAX_VALUE }
        val next = PriorityQueue(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        cost[start] = 0
        next += 0 to start
        while (next.isNotEmpty()) {
            val (d, state) = next.remove()
            if (d != cost[state]) continue
            val p = state % area
            val mask = state / area
            if (p == exitCell) return chain(prev, start, state).map { it % area }
            for ((n, _) in around(p)) {
                if (level.grid[n] == Level.WALL) continue
                val gate = gates[n]
                if (gate != null && !gate.open && mask and keyBits.getValue(gate.key) == 0) continue
                val id = (mask or keyAt[n]) * area + n
                val nv = d + if (level.grid[n] == Level.BRICK) 12 else 1
                if (nv >= cost[id]) continue
                cost[id] = nv
                prev[id] = state
                next += nv to id
            }
        }
        error("Arcade $mapId: no physical route to exit from ${pos()}, keys=${player.keys}")
    }

    var blasts = 0
    while (!game.roundConcluded) {
        check(blasts < 150 && walked < 5000) { "Arcade $mapId: scripted route exceeded its budget" }
        val plan = plannedRoute()
        val open = plan.takeWhile { level.grid[it] != Level.BRICK }
        for (p in open) move(p)
        if (game.roundConcluded) break
        val target = plan.getOrNull(open.size) ?: error("Arcade $mapId: exit reached without a verdict")
        val start = pos()
        val fromPlayer = paths(start, openable = true)
        data class Clear(val approach: List<Int>, val retreat: List<Int>, val hits: List<Int>)
        val choices = mutableListOf<Clear>()
        for (p in fromPlayer.indices) {
            if (fromPlayer[p] < 0) continue
            val adjacent = around(p).map { it.first }
            val hits = adjacent.filter { level.grid[it] == Level.BRICK }
            if (hits.isEmpty()) continue
            val safe = paths(p, openable = false)
            val retreat = safe.indices.asSequence().filter { safe[it] >= 0 && it != p && it !in adjacent }
                .map { chain(safe, p, it) }.minByOrNull { it.size } ?: continue
            if (retreat.size <= 4) choices += Clear(chain(fromPlayer, start, p), retreat, hits)
        }
        fun distance(p: Int) = abs(p % w - target % w) + abs(p / w - target / w)
        val clear = choices.minWithOrNull(compareBy<Clear> { it.hits.minOf(::distance) }
            .thenBy { it.approach.size + it.retreat.size }.thenByDescending { it.hits.size })
            ?: error("Arcade $mapId: no safe blast position to open tile $target")
        clear.approach.forEach { move(it) }
        clear.retreat.forEachIndexed { i, p -> move(p, placeBomb = i == 0) }
        check(game.bombs.size == 1)
        repeat(80) { if (game.bombs.isNotEmpty() || game.flames.isNotEmpty()) tick() }
        check(game.bombs.isEmpty() && game.flames.isEmpty() && player.activeBombs == 0)
        check(clear.hits.all { level.grid[it] == Level.FREE })
        blasts++
    }

    repeat(49) { tick() }
    check(game.won && game.finished && exit.open && exit.key in player.keys)
    report(StageRouteFrame.Finish)
    return walked to blasts
}
