package it.pryder.explodearena

/** Pure, audio-thread-confined ownership. Discard callbacks from abandoned requests. */
internal class MusicFocus {
    enum class Signal { GAIN, TEMPORARY_LOSS, PERMANENT_LOSS }
    enum class Action { NONE, RESUME, PAUSE, STOP }

    private var generation = 0L
    private var active: Long? = null
    var granted = false
        private set

    fun acquire(request: (Long) -> Boolean): Boolean {
        if (active != null) return granted
        val token = ++generation
        if (!request(token)) return false
        active = token
        granted = true
        return true
    }

    fun receive(token: Long, signal: Signal): Action {
        if (active != token) return Action.NONE
        return when (signal) {
            Signal.GAIN -> if (granted) Action.NONE else {
                granted = true
                Action.RESUME
            }
            Signal.TEMPORARY_LOSS -> if (!granted) Action.NONE else {
                granted = false
                Action.PAUSE
            }
            Signal.PERMANENT_LOSS -> {
                clear()
                Action.STOP
            }
        }
    }

    fun clear() {
        granted = false
        active = null
    }
}
