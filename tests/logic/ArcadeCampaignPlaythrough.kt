package it.pryder.explodearena

import kotlin.random.Random

/** Walks production Game objects from the actual spawn through the exit.
 * Enemy combat and random loot are isolated in this fixture; it verifies level progression. */
internal fun checkArcadeCampaignLevel(mapId: Int, level: Level): Pair<Int, Int> {
    val noDrops = object : Random() {
        override fun nextBits(bitCount: Int): Int = if (bitCount == 0) 0 else -1 ushr (32 - bitCount)
    }
    val game = Game(Assets(level), Mode.ADVENTURE, mapId, "worker", 0,
        rnd = Random(mapId), bonusRandom = noDrops)
    game.aliens.clear() // Real map/doors/keys; enemy behavior is covered by separate fixtures.
    val trace = mutableListOf<StageRouteFrame>()
    val result = driveArcadeCampaignLevel(mapId, game, onFrame = if (mapId == 0) { f -> trace.add(f); Unit } else null)
    if (mapId == 0) {
        check(trace == StageRouteFrame.entries.toList()) { "Unexpected Stage 1 checkpoints: $trace" }
        println("PASS Stage 1 visual route checkpoints from spawn to real exit")
    }
    check(game.assets.playedSounds.count { it == "key_collect" } == game.keyItems.count { it.taken })
    check(game.assets.playedSounds.count { it == "door_open" } == game.doors.count { it.open })
    return result
}
