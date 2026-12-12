package it.pryder.explodearena

import kotlin.math.abs
import kotlin.math.sqrt

/** Visual-only distance sampling. Call only on a simulated walking segment, never on teleports. */
internal class FootstepDust(private val spacing: Float = 7f) {
    internal data class Contact(val x: Float, val y: Float, val dx: Float, val dy: Float)
    private var walked = 0f
    private var side = -1f

    init { require(spacing.isFinite() && spacing >= 1f) }

    fun reset() { walked = 0f; side = -1f }

    fun advance(x0: Float, y0: Float, x1: Float, y1: Float, dustyAt: (Float, Float) -> Boolean,
                emit: (Contact) -> Unit) {
        val vx = x1 - x0
        val vy = y1 - y0
        if (!vx.isFinite() || !vy.isFinite()) { reset(); return }
        if (abs(vx) > 32f || abs(vy) > 32f) { reset(); return } // discontinuity, never draw a trail
        val distance = sqrt(vx * vx + vy * vy)
        if (distance == 0f) return
        val dx = vx / distance
        val dy = vy / distance
        var next = spacing - walked
        while (next <= distance) {
            val cx = x0 + dx * next
            val cy = y0 + dy * next
            val x = cx - dx * 1.3f - dy * 0.9f * side
            val y = cy - dy * 1.3f + dx * 0.9f * side
            // Test the actual foot position, not the originating tile or the sprite's head.
            if (dustyAt(x, y)) emit(Contact(x, y, dx, dy))
            side = -side
            next += spacing
        }
        walked = (distance - (next - spacing)).coerceIn(0f, spacing)
    }
}
