package it.pryder.explodearena

import kotlin.math.min

/** Same arena, two information rows and Menu touch region as the native Arcade HUD. */
internal data class FaithfulStageHudLayout(
    val bar: HudBox, val lives: HudBox, val keys: HudBox, val score: HudBox,
    val life: HudBox, val gear: HudBox, val menu: HudBox,
) {
    companion object {
        fun create(width: Float, height: Float, arena: Float): FaithfulStageHudLayout? {
            if (!width.isFinite() || !height.isFinite() || !arena.isFinite() ||
                width < 240f || height <= 0f || arena !in 0f..height) return null
            val strip = height - arena
            val stick = TouchControls.forSurface(width,height,arena).stick
            val header = min(min(height * .091f, width * .17f),
                stick.y - stick.radius - arena - strip * .015f)
            if (header < 35f) return null
            val bar = HudBox(0f,arena,width,arena+header)
            fun cell(l: Float, r: Float, t: Float, b: Float) =
                HudBox(width*l, arena+header*t, width*r, arena+header*b)
            return FaithfulStageHudLayout(bar,
                cell(.032f,.187f,.15f,.49f), cell(.20f,.42f,.15f,.49f),
                cell(.433f,.75f,.15f,.49f), cell(.032f,.33f,.58f,.90f),
                cell(.345f,.75f,.58f,.90f),
                HudBox(width*.78f,arena+height*.015f,width*.97f,arena+height*.065f))
        }
    }
}
