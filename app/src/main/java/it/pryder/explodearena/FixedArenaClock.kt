package it.pryder.explodearena

/** Native gameplay steps at the original 32 Hz independently from the Canvas refresh. */
internal class FixedArenaClock {
    companion object {
        const val TICKS_PER_SECOND = 32
        const val STEP_SECONDS = 1f / TICKS_PER_SECOND
        const val STEP_NANOS = 1_000_000_000L / TICKS_PER_SECOND
        private const val MAX_CATCH_UP = 8
    }

    private var pendingNanos = 0L

    /** Drop inactive time and cap stall catch-up so a blocked UI never replays seconds of gameplay. */
    fun consume(elapsedNanos: Long, active: Boolean): Int {
        if (!active) {
            reset()
            return 0
        }
        pendingNanos += elapsedNanos.coerceIn(0, MAX_CATCH_UP * STEP_NANOS)
        val steps = (pendingNanos / STEP_NANOS).toInt()
        pendingNanos -= steps * STEP_NANOS
        return steps
    }

    val fraction get() = pendingNanos.toFloat() / STEP_NANOS

    fun reset() { pendingNanos = 0L }
}

/** Render-thread diagnostics. These are submission intervals, not GPU presentation times. */
internal class FrameWindow {
    private val intervals = IntArray(251)
    private val work = IntArray(251)
    private val touch = IntArray(251)
    private var frames = 0
    private var inputs = 0
    private var last = 0L
    private var elapsed = 0L
    private var stalls = 0
    private fun bin(nanos: Long) = ((nanos + 500_000) / 1_000_000).coerceIn(0,250).toInt()
    private fun percentile(hist: IntArray, count: Int): Int {
        if (count == 0) return -1
        var target = (count*95+99)/100
        for (i in hist.indices) {
            target -= hist[i]
            if (target <= 0) return i
        }
        return hist.lastIndex
    }
    fun input(delayMillis: Long) {
        touch[delayMillis.coerceIn(0,250).toInt()]++
        inputs++
    }
    fun reset() {
        if (frames != 0) { intervals.fill(0); work.fill(0) }
        if (inputs != 0) touch.fill(0)
        frames = 0
        inputs = 0
        last = 0L
        elapsed = 0L
        stalls = 0
    }
    fun posted(now: Long, started: Long): String? {
        val delta = now-last
        val first = last == 0L
        last = now
        if (first) return null
        intervals[bin(delta)]++
        work[bin(now-started)]++
        if (delta > 33_333_334L) stalls++
        frames++
        elapsed += delta
        if (elapsed < 5_000_000_000L) return null
        val rate = frames*1_000_000_000L / elapsed
        val result = "postsPerSec=$rate intervalP95ms=${percentile(intervals,frames)} " +
            "loopP95ms=${percentile(work,frames)} over33ms=$stalls " +
            "touchQueueP95ms=${percentile(touch,inputs)} events=$inputs"
        reset()
        last = now
        return result
    }
}
