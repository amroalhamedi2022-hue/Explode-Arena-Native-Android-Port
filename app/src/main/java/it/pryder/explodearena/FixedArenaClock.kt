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
