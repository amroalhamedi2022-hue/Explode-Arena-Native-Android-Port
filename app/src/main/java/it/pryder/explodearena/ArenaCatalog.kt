package it.pryder.explodearena

/** Mode eligibility shared by the Android menus and bundled-level regression suite. */
internal object ArenaCatalog {
    val adventure = (0..17).toList()
    val battle = (18..40).toList()
    val domination = listOf(18, 19, 20, 22, 24, 25, 26, 28, 29, 31, 33, 34, 35, 36, 37, 39, 40)
    val ctf = listOf(18, 20, 23, 25, 26, 27, 28, 29, 32, 34, 35, 36, 40)

    fun maxCpus(index: Int): Int = if (index == 20 || index == 38) 1 else 3
}
