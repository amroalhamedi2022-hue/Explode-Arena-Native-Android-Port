package it.pryder.explodearena

/** Priorities recovered at the original ARM playback call sites, not volume levels. */
internal object SoundCuePriority {
    const val CTF_FLAG_PICKUP = 3

    fun forEffect(name: String): Int = when (name) {
        "bomb_place", "bonus" -> 3
        "worker_death", "girl_death", "fatman_death", "skater_death", "door_open" -> 4
        "bomb_explode2", "key_collect" -> 5
        else -> 1 // leave unverified cues at the port's prior priority
    }
}
