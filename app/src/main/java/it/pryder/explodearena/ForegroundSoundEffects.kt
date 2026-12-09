package it.pryder.explodearena

/** One-shots must not survive a lost Android surface or replay after resuming. */
internal class ForegroundSoundEffects(
    private val maxStreams: Int,
    private val start: (Int, Float) -> Int,
    private val stop: (Int) -> Unit,
    private val close: () -> Unit,
) {
    init { require(maxStreams > 0) }

    private val recent = ArrayDeque<Int>()
    private var foreground = false
    private var released = false

    @Synchronized
    fun setForeground(active: Boolean) {
        if (released) return
        foreground = active
        if (!active) stopAll()
    }

    @Synchronized
    fun play(sample: Int, gain: Float) {
        if (!foreground || released || sample <= 0 || !gain.isFinite() || gain <= 0f) return
        // All one-shots use equal SoundPool priority, so it steals the oldest stream.
        val stream = start(sample, gain.coerceAtMost(1f))
        if (stream != 0) {
            if (recent.size == maxStreams) recent.removeFirst()
            recent.addLast(stream)
        }
    }

    @Synchronized
    fun release() {
        if (released) return
        released = true
        foreground = false
        stopAll()
        close()
    }

    private fun stopAll() {
        while (recent.isNotEmpty()) stop(recent.removeFirst())
    }
}
