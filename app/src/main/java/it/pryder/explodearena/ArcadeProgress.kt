package it.pryder.explodearena

/** A local Android checkpoint, independent from the Symbian save format. */
internal class ArcadeProgress(private val levelCount: Int, storedMask: Int = 0) {
    enum class Continuation { RETRY, NEXT_LEVEL, LEVEL_SELECT }

    init { require(levelCount in 1..30) }
    private val validMask = (1 shl levelCount) - 1
    var completedMask = storedMask.coerceAtLeast(0) and validMask
        private set

    val completedCount get() = Integer.bitCount(completedMask)
    val complete get() = completedMask == validMask

    fun isCleared(index: Int): Boolean =
        index in 0 until levelCount && completedMask and (1 shl index) != 0

    fun suggestedIndex(): Int = (0 until levelCount).firstOrNull { !isCleared(it) } ?: levelCount - 1

    /** Returns true only when the clear changes persisted state. */
    fun recordOutcome(index: Int, won: Boolean): Boolean {
        if (!won || index !in 0 until levelCount || isCleared(index)) return false
        completedMask = completedMask or (1 shl index)
        return true
    }

    fun continuation(index: Int, won: Boolean, justCompleted: Boolean = false): Continuation = when {
        !won -> Continuation.RETRY
        index !in 0 until levelCount - 1 || justCompleted -> Continuation.LEVEL_SELECT
        else -> Continuation.NEXT_LEVEL
    }
}
