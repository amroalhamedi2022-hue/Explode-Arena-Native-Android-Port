package it.pryder.explodearena

import kotlin.math.min

internal data class HudBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) * .5f
    val centerY get() = (top + bottom) * .5f
    fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
}

/** Operates within the existing HUD strip and does not alter the arena or touch control geometry. */
internal data class ArcadePauseLayout(val card: HudBox, val leave: HudBox, val resume: HudBox)

internal data class ArcadeHudLayout(
    val top: Float, val bottom: Float, val lives: HudBox, val keys: HudBox, val score: HudBox,
    val menu: HudBox, val life: HudBox, val bombs: HudBox, val range: HudBox, val speed: HudBox,
) {
    companion object {
        fun pause(width: Float, arenaHeight: Float): ArcadePauseLayout {
            val w = min(width * .82f, arenaHeight * 1.6f)
            val h = min(w * .53f, arenaHeight * .61f)
            val left = (width - w) * .5f
            val top = (arenaHeight - h) * .46f
            val card = HudBox(left, top, left + w, top + h)
            fun button(a: Float, b: Float) = HudBox(left + w*a, top + h*.63f, left + w*b, top + h*.88f)
            return ArcadePauseLayout(card, button(.09f,.47f), button(.53f,.91f))
        }

        fun create(width: Float, height: Float, top: Float, remote: Boolean): ArcadeHudLayout? {
            if (width < 240f || !width.isFinite() || !height.isFinite() || !top.isFinite() || top !in 0f..height) return null
            val controls = TouchControls.forSurface(width, height, top)
            val strip = height - top
            val stickTop = controls.stick.y - controls.stick.radius
            val remoteTop = (controls.bomb.y - controls.bomb.radius * 2.15f).coerceAtLeast(top + height * .08f)
            val end = min(stickTop, if (remote) remoteTop else height) - (strip * .02f).coerceAtLeast(4f)
            if (end - top < 50f) return null
            val h = min(end - top, width * .205f)
            val gap = width * .012f
            val inset = width * .035f
            val left = inset
            val span = width - 2 * inset
            val rowTop = top + h * .11f
            val rowEnd = top + h * .57f
            val subTop = top + h * .65f
            val subEnd = top + h * .96f
            fun tile(a: Float, b: Float, secondary: Boolean = false): HudBox {
                return HudBox(left + a * span, if (secondary) subTop else rowTop,
                    left + b * span - gap, if (secondary) subEnd else rowEnd)
            }
            return ArcadeHudLayout(top, top + h,
                tile(0f, .19f), tile(.19f, .46f), tile(.46f, .76f), tile(.78f, 1f),
                tile(0f, .32f, true), tile(.33f, .55f, true), tile(.55f, .77f, true), tile(.77f, 1f, true))
        }
    }
}
