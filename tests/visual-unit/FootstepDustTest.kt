package it.pryder.explodearena

import kotlin.math.abs

fun main() {
    fun contacts(segments: List<Pair<Float, Float>>, dusty: (Float, Float) -> Boolean = { _, _ -> true }) =
        buildList {
            val dust = FootstepDust()
            for ((a, b) in segments) dust.advance(a, 8f, b, 8f, dusty, ::add)
        }
    val steps = contacts(listOf(0f to 21f))
    check(steps.size == 3 && steps.map { it.y > 8f } == listOf(false, true, false))
    val split = contacts(listOf(0f to 2f, 2f to 10f, 10f to 13f, 13f to 21f))
    check(steps.zip(split).all { (a,b) -> abs(a.x-b.x) < 1e-5f && a.y == b.y } && split.size == steps.size)
    check(contacts(listOf(0f to 0f, 0f to 0f)).isEmpty())
    check(contacts(listOf(0f to 21f)) { x, _ -> x in 8f..16f }.size == 1)
    val teleport = contacts(listOf(0f to 4f, 4f to 84f, 84f to 90f))
    check(teleport.isEmpty())
    val left = contacts(listOf(14f to 0f))
    check(left.size == 2 && left.first().dx == -1f && left.first().x > 7f)
    check(contacts(listOf(0f to 21f)) { _, _ -> false }.isEmpty())
    println("FootstepDust: 7 checks passed (stride, split, idle, terrain boundary, teleport, reverse, hard ground)")
}
