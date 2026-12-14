package it.pryder.explodearena

import kotlin.math.abs

/** ARM LCG; overflow intentional. Bounded/float adapters are port-specific. */
class OriginalRandom(seed: Int) {
    companion object { fun fromClock() = OriginalRandom((System.nanoTime() / 1_000_000L).toInt()) }
    var state = seed
        private set
    fun nextWord(): Int { state = state * 20077 + 12345; return state }
    fun nextByte(): Int = nextWord() and 255
    fun nextFloat(): Float = (nextWord() ushr 8) / 16777216f
    fun nextInt(bound: Int): Int { require(bound > 0); return ((nextWord().toLong() and 0xffffffffL) % bound).toInt() }
}

/** Weighted A* from Symbian 0x1000112c; costs 0x10036890/0x100368c8.
 * Multi-goal heuristic is an adaptation. Direction penalty is indexed by the player slot. */
internal object OriginalAi {
    const val SOLID = 1
    const val BRICK = 2
    const val BOMB = 4
    const val NORMAL_ACTOR_MASK = BRICK
    const val PREDICTED = 16
    const val FLAME = 32
    fun cost(flags: Int, actorMask: Int): Int = when {
        flags and SOLID != 0 -> 100
        flags and actorMask != 0 -> 8
        flags and PREDICTED != 0 -> 10
        else -> 1
    }
    fun alternativeCost(flags: Int): Int = when {
        flags and SOLID != 0 -> 100
        flags and BRICK != 0 -> 40
        flags and PREDICTED != 0 -> 10
        else -> 1
    }
    fun exclusion(stall: Int) = if (stall > 90) 0x21 else 0x31
    fun escapeExclusion(actorMask: Int) = 0x25 or actorMask
    fun penaltyDirection(playerSlot: Int) = when(playerSlot) { 0 -> UP; 1 -> DOWN; 2 -> LEFT; 3 -> RIGHT; else -> -1 }
    fun failed(stall: Int): Int = if (stall >= 154) 0 else stall + 1
    fun resetOnDecision(byte: Int, difficulty: Int) = byte >= intArrayOf(64,128,224)[difficulty.coerceIn(0,2)]
    private val order = intArrayOf(LEFT, RIGHT, UP, DOWN)
    // One workspace per match. Searches are synchronous and never share state between games.
    class Search(val size: Int) {
        val g = IntArray(size)
        val priority = IntArray(size)
        val first = IntArray(size)
        val open = IntArray(size)
        val inOpen = BooleanArray(size)
        val heuristic = IntArray(size)

        // Exact Manhattan distance to the nearest target, ignoring blockers like the old
        // minimum over goals. Two raster passes avoid scanning every goal per cell.
        fun distances(w: Int, goals: IntArray) {
            val a = heuristic
            a.fill(size * 5)
            for (goal in goals) a[goal] = 0
            for (i in a.indices) {
                if (i >= w) a[i] = minOf(a[i],a[i-w]+5)
                if (i%w != 0) a[i] = minOf(a[i],a[i-1]+5)
            }
            for (i in a.lastIndex downTo 0) {
                if (i+w < size) a[i] = minOf(a[i],a[i+w]+5)
                if (i%w != w-1) a[i] = minOf(a[i],a[i+1]+5)
            }
        }
    }
    fun firstStep(w: Int, h: Int, flags: IntArray, blocked: BooleanArray, source: Int,
                  goals: IntArray, exclusion: Int, actorMask: Int = 0, directionPenalty: Int = -1,
                  alternative: Boolean = false, search: Search = Search(w*h)): Int {
        if (goals.isEmpty() || source in goals) return -1
        val g = search.g
        val priority = search.priority
        val first = search.first
        val open = search.open
        val inOpen = search.inOpen
        g.fill(Int.MAX_VALUE)
        inOpen.fill(false)
        var count = 0
        val single = goals.size == 1
        val goal = goals[0]
        if (!single) search.distances(w,goals)
        fun estimate(i: Int) = if (single) 5*(abs(goal%w-i%w)+abs(goal/w-i/w)) else search.heuristic[i]
        val penaltyDir = penaltyDirection(directionPenalty)
        g[source] = 0; priority[source] = estimate(source); open[count++] = source; inOpen[source] = true
        while (count > 0) {
            var best = 0
            for (i in 1 until count) if (priority[open[i]] < priority[open[best]]) best = i
            val cur = open[best]; open[best] = open[--count]; inOpen[cur] = false
            for (d in order) {
                val x = cur%w + DX[d]; val y = cur/w + DY[d]
                if (x !in 0 until w || y !in 0 until h) continue
                val n = y*w+x
                if (blocked[n] || flags[n] and exclusion != 0) continue
                val nextCost = g[cur] + if (alternative) alternativeCost(flags[n]) else cost(flags[n],actorMask)
                if (nextCost >= g[n]) continue
                g[n] = nextCost; first[n] = if (cur == source) d else first[cur]
                if (if (single) n == goal else search.heuristic[n] == 0) return first[n]
                priority[n] = nextCost + estimate(n) + if(d == penaltyDir) 60 else 0
                if (!inOpen[n]) { open[count++] = n; inOpen[n] = true }
            }
        }
        return -1
    }

    /** Weighted escape search, with original exclusion and direction penalty. The
     * edge guard preserves fuse safety in the variable-timestep Android engine. */
    fun escapeStep(w: Int, h: Int, flags: IntArray, source: Int, actorMask: Int,
                   playerSlot: Int, maxSteps: Int, edgeAllowed: (Int, Int, Int) -> Boolean): Int {
        val mask = escapeExclusion(actorMask)
        val penalty = penaltyDirection(playerSlot)
        data class Node(val cell: Int, val steps: Int, val cost: Int, val first: Int)
        val open = ArrayList<Node>(); val best = HashMap<Long, Int>()
        fun key(cell: Int, steps: Int) = steps.toLong() * flags.size + cell
        open.add(Node(source, 0, 0, -1)); best[key(source,0)] = 0
        while (open.isNotEmpty()) {
            var i = 0
            for (j in 1 until open.size) if (open[j].cost < open[i].cost) i = j
            val at = open[i]; open[i] = open.last(); open.removeAt(open.lastIndex)
            if (best[key(at.cell,at.steps)] != at.cost) continue
            if (at.cell != source && flags[at.cell] and PREDICTED == 0) return at.first
            if (at.steps >= maxSteps) continue
            for (d in order) {
                val x = at.cell%w + DX[d]; val y = at.cell/w + DY[d]
                if (x !in 0 until w || y !in 0 until h) continue
                val n = y*w+x
                if (n == source || flags[n] and mask != 0 || !edgeAllowed(at.cell,n,at.steps+1)) continue
                val value = at.cost + cost(flags[n],actorMask) + if (d==penalty) 60 else 0
                val k = key(n,at.steps+1)
                if (value >= (best[k] ?: Int.MAX_VALUE)) continue
                best[k] = value
                open.add(Node(n,at.steps+1,value,if(at.first<0)d else at.first))
            }
        }
        return -1
    }

}
