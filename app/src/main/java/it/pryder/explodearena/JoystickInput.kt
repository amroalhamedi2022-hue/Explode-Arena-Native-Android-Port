package it.pryder.explodearena

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

internal enum class StickDirection { UP, RIGHT, DOWN, LEFT }

internal data class TouchPoint(val x: Float, val y: Float, val radius: Float) {
    fun contains(px: Float, py: Float, margin: Float = 1f): Boolean =
        radius > 0f && hypot(px - x, py - y) <= radius * margin
}

/** Keep both controls inside the strip and the joystick out of the right-hand action area. */
internal data class TouchControls(val stick: TouchPoint, val bomb: TouchPoint) {
    companion object {
        const val STICK_HIT_MARGIN = 1.22f
        const val BOMB_HIT_MARGIN = 1.4f

        fun forSurface(width: Float, height: Float, top: Float): TouchControls {
            val strip = (height - top).coerceAtLeast(0f)
            val radius = min(width.coerceAtLeast(0f) * .172f, strip * .30f)
            val y = top + strip * .615f
            val bombRadius = radius * .72f
            return TouchControls(
                TouchPoint(width * .075f + radius, y, radius),
                TouchPoint(width * .93f - bombRadius, y, bombRadius)
            )
        }
    }
}

/** A continuously moving thumb cap with a stable, cardinal-only game input. */
internal class JoystickInput {
    var activePointer = -1
        private set
    var direction: StickDirection? = null
        private set
    var knobX = 0f
        private set
    var knobY = 0f
        private set

    fun capture(pointer: Int, x: Float, y: Float, base: TouchPoint): Boolean {
        if (pointer < 0 || activePointer >= 0 || !base.contains(x, y, TouchControls.STICK_HIT_MARGIN)) return false
        activePointer = pointer
        move(pointer, x, y, base)
        return true
    }

    fun move(pointer: Int, x: Float, y: Float, base: TouchPoint): Boolean {
        if (activePointer < 0 || pointer != activePointer) return false
        if (base.radius <= 0f || !x.isFinite() || !y.isFinite()) {
            center()
            return true
        }
        val dx = (x - base.x) / base.radius
        val dy = (y - base.y) / base.radius
        val distance = hypot(dx, dy)
        val travel = if (distance > 0f) min(1f, .51f / distance) else 1f
        knobX = dx * travel
        knobY = dy * travel

        val previous = direction
        val threshold = if (previous == null) .23f else .16f
        direction = if (distance <= threshold) null else {
            val latchedX = when (previous) {
                StickDirection.RIGHT -> dx >= 0f
                StickDirection.LEFT -> dx <= 0f
                else -> false
            }
            val latchedY = when (previous) {
                StickDirection.UP -> dy <= 0f
                StickDirection.DOWN -> dy >= 0f
                else -> false
            }
            when {
                latchedX && abs(dy) < abs(dx) * 1.23f -> previous
                latchedY && abs(dx) < abs(dy) * 1.23f -> previous
                abs(dx) >= abs(dy) -> if (dx >= 0f) StickDirection.RIGHT else StickDirection.LEFT
                else -> if (dy >= 0f) StickDirection.DOWN else StickDirection.UP
            }
        }
        return true
    }

    fun release(pointer: Int): Boolean {
        if (activePointer < 0 || pointer != activePointer) return false
        reset()
        return true
    }

    fun reset() {
        activePointer = -1
        center()
    }

    private fun center() {
        direction = null
        knobX = 0f
        knobY = 0f
    }
}
