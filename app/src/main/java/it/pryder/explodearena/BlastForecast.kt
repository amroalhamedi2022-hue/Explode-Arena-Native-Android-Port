package it.pryder.explodearena

import java.util.PriorityQueue

/** One projection for both pathfinding flags and first-arrival blast deadlines. */
internal object BlastForecast {
    data class Source(val cell: Int, val fuseSeconds: Float, val hits: Set<Int>)
    data class Grid(
        val deadlines: FloatArray, val threatened: BooleanArray,
        val bombCells: BooleanArray, val activeFlames: BooleanArray,
    )
    private data class Arrival(val source: Int, val seconds: Float)

    fun predict(cellCount: Int, sources: List<Source>, liveFlameCells: IntArray, delay: Float): Grid {
        require(delay >= 0f && delay.isFinite())
        val deadlines = FloatArray(cellCount) { Float.POSITIVE_INFINITY }
        val threatened = BooleanArray(cellCount)
        val bombCells = BooleanArray(cellCount)
        val activeFlames = BooleanArray(cellCount)
        for (cell in liveFlameCells) if (cell in deadlines.indices) {
            deadlines[cell] = 0f
            threatened[cell] = true
            activeFlames[cell] = true
        }

        // Cell-indexed chain edges avoid rechecking every bomb against every
        // other bomb for each relaxation pass. Multiple entries can share a
        // cell when a hypothetical placement is included in the forecast.
        val bombsAt = arrayOfNulls<MutableList<Int>>(cellCount)
        val times = FloatArray(sources.size) { i -> sources[i].fuseSeconds.coerceAtLeast(0f) }
        val queue = PriorityQueue<Arrival>(compareBy(Arrival::seconds))
        for ((i, source) in sources.withIndex()) {
            if (source.cell in bombsAt.indices) {
                bombCells[source.cell] = true
                bombsAt[source.cell] = (bombsAt[source.cell] ?: mutableListOf()).also { it.add(i) }
            }
            if (times[i].isFinite()) queue.add(Arrival(i,times[i]))
        }

        // Delay is nonnegative: the earliest live source settles before any
        // later arrival, including remote bombs ignited by a timed neighbor.
        while (queue.isNotEmpty()) {
            val (index, seconds) = queue.remove()
            if (seconds != times[index]) continue
            val chained = seconds + delay
            for (cell in sources[index].hits) {
                val neighbors = bombsAt.getOrNull(cell) ?: continue
                for (next in neighbors) if (chained < times[next]) {
                    times[next] = chained
                    queue.add(Arrival(next,chained))
                }
            }
        }
        for ((i, source) in sources.withIndex()) for (cell in source.hits) {
            if (cell !in deadlines.indices) continue
            threatened[cell] = true // untriggered remote bombs remain a hazard
            deadlines[cell] = minOf(deadlines[cell],times[i])
        }
        return Grid(deadlines,threatened,bombCells,activeFlames)
    }
}
