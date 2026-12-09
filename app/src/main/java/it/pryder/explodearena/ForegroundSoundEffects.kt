package it.pryder.explodearena

/** One-shots must not survive a lost Android surface or replay after resuming. */
internal class ForegroundSoundEffects(
    private val start: (Int, Float, Int) -> Int,
    private val stop: (Int) -> Unit,
    private val silence: () -> Unit,
    private val close: () -> Unit,
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private data class Stream(val id: Int, val started: Long)

    private val recent = ArrayDeque<Stream>()
    private var foreground = false
    private var released = false

    @Synchronized
    fun setForeground(active: Boolean) {
        if (released || foreground == active) return
        foreground = active
        if (!active) stopAll()
    }

    @Synchronized
    fun play(sample: Int, gain: Float, priority: Int) {
        if (!foreground || released || sample <= 0 || !gain.isFinite() || gain <= 0f || priority < 1) return
        val now = monotonicMillis()
        while (recent.isNotEmpty() && now - recent.first().started >= KEEP_STREAM_MS) recent.removeFirst()
        val stream = start(sample, gain.coerceAtMost(1f), priority)
        if (stream != 0) recent.addLast(Stream(stream, now))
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
        // SoundPool can reuse a naturally finished slot or evict by priority. Never
        // infer that the oldest tracked stream was the one it removed. Pause the
        // whole pool for coverage, stop recent one-shots, and never autoResume.
        silence()
        while (recent.isNotEmpty()) stop(recent.removeFirst().id)
    }

    private companion object {
        // All bundled one-shots play once at rate 1, and are shorter than this window.
        const val KEEP_STREAM_MS = 10_000L
    }
}
