package it.pryder.explodearena

/** Arcade stage picker geometry in the same 176 × 208 menu coordinates as GameView. */
internal object ArcadeStageLayout {
    data class Card(val index: Int, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val centerX: Float get() = (left + right) * .5f
        fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
    }

    const val MAX_STAGES = 18
    fun card(index: Int): Card {
        require(index in 0 until MAX_STAGES)
        val left = 10 + (index % 3) * 54
        val top = 39 + (index / 3) * 24
        return Card(index, left, top, left + 48, top + 20)
    }
}
