package it.pryder.explodearena

/** Data from explode.nps, PAK entry 19, first block. ARM 0x10036e38..0x10036fc0,
 *  0x10025d40 and 0x10026008. Frame commands store end,start,wait,repeat.
 *  Timing uses existing 32 Hz logical clock. Non-frame events are retained in docs. */
internal object OriginalCharacterMotion {
    data class Range(val first: Int, val last: Int, val wait: Int, val repeat: Int)
    data class Clip(val asset: String, val ranges: List<Range>) {
        val frames: List<Int> = ranges.flatMap { r ->
            val values = if (r.first <= r.last) r.first..r.last else r.first downTo r.last
            List(r.repeat.coerceAtLeast(1)) { values.flatMap { f -> List(r.wait+1) { f } } }.flatten()
        }
        fun at(seconds: Float, loop: Boolean = true): Int {
            val tick = (seconds.coerceAtLeast(0f)*32f).toInt()
            return frames[if (loop) tick % frames.size else tick.coerceAtMost(frames.lastIndex)]
        }
    }
    private fun clip(asset: String, vararg r: Range) = Clip(asset, r.toList())
    private fun r(first: Int,last: Int,wait: Int,repeat: Int) = Range(first,last,wait,repeat)
    private val worker = listOf(
        clip("worker", r(16,16,16,1), r(16,23,2,1), r(22,20,2,4), r(23,16,2,1), r(16,16,16,1)),
        clip("original_1", r(16,23,2,1)),
        clip("worker", r(0,0,16,1), r(0,6,2,1), r(7,5,2,1), r(6,6,2,1), r(5,0,2,1), r(0,0,32,1), r(0,0,16,1)),
        clip("original_1", r(0,7,2,1)),
        clip("worker", r(24,24,16,1), r(24,31,2,1), r(30,29,2,4), r(31,24,2,1), r(24,24,16,1)),
        clip("original_1", r(24,31,2,1)),
        clip("worker", r(8,8,16,1), r(8,15,2,1), r(13,15,2,4), r(15,8,2,1), r(8,8,16,1)),
        clip("original_1", r(8,15,2,1)),
        clip("death", r(0,10,3,1), r(10,10,24,1)),
    )
    private val girl = listOf(
        clip("girl", r(16,23,1,1), r(23,18,4,1), r(18,22,4,1), r(21,17,6,1), r(16,16,8,1)),
        clip("original_6", r(0,2,1,1), r(3,3,2,1), r(4,6,1,1), r(7,7,2,1)),
        clip("girl", r(0,7,1,1), r(7,4,4,1), r(4,7,4,1), r(7,1,6,1), r(0,0,8,1)),
        clip("original_7", r(0,2,1,1), r(3,3,2,1), r(4,6,1,1), r(7,7,2,1)),
        clip("girl", r(24,31,1,1), r(31,27,4,1), r(27,31,4,1), r(31,25,6,1), r(24,24,8,1)),
        clip("original_8", r(0,2,1,1), r(3,3,2,1), r(4,6,1,1), r(7,7,2,1)),
        clip("girl", r(8,15,1,1), r(15,10,4,1), r(11,15,4,1), r(15,9,6,1), r(8,8,8,1)),
        clip("original_9", r(0,2,1,1), r(3,3,2,1), r(4,6,1,1), r(7,7,2,1)),
        clip("original_10", r(0,15,1,1), r(15,15,32,1), r(15,15,1,1), r(15,15,1,1), r(15,15,1,1)),
    )
    private val fatman = listOf(
        clip("fatman", r(16,16,32,1), r(16,19,3,1), r(19,19,10,1), r(19,23,3,1), r(23,23,10,1), r(23,19,3,1), r(19,19,10,1), r(19,16,3,1), r(16,16,32,1)),
        clip("original_12", r(0,7,1,1)),
        clip("fatman", r(0,0,32,1), r(0,3,3,1), r(3,3,10,1), r(4,7,3,1), r(7,7,10,1), r(7,3,3,1), r(3,3,10,1), r(3,0,3,1), r(0,0,32,1)),
        clip("original_13", r(0,7,1,1)),
        clip("fatman", r(24,24,32,1), r(24,27,3,1), r(27,27,10,1), r(27,31,3,1), r(31,31,10,1), r(31,24,3,1), r(24,24,32,1)),
        clip("original_14", r(0,7,1,1)),
        clip("fatman", r(8,8,32,1), r(8,11,3,1), r(11,11,10,1), r(11,15,3,1), r(15,15,10,1), r(15,11,3,1), r(11,11,10,1), r(11,8,3,1), r(8,8,32,1)),
        clip("original_15", r(0,7,1,1)),
        clip("original_16", r(0,14,1,1), r(14,14,2,1), r(15,15,30,1), r(15,15,1,1), r(15,15,1,1), r(15,15,1,1)),
    )
    private val skater = listOf(
        clip("skater", r(17,17,16,1), r(16,23,4,3)),
        clip("original_18", r(16,23,2,1)),
        clip("skater", r(1,1,16,1), r(0,7,4,3)),
        clip("original_18", r(0,7,2,1)),
        clip("skater", r(25,25,16,1), r(24,31,4,3)),
        clip("original_18", r(24,31,2,1)),
        clip("skater", r(9,9,16,1), r(8,15,4,3)),
        clip("original_18", r(8,15,2,1)),
        clip("death", r(0,9,1,1), r(10,10,12,1)),
    )
    private val alien = listOf(
        clip("alien", r(16,16,0,1)),
        clip("alien", r(16,23,2,1)),
        clip("alien", r(0,0,0,1)),
        clip("alien", r(0,7,2,1)),
        clip("alien", r(24,24,0,1)),
        clip("alien", r(24,31,2,1)),
        clip("alien", r(8,8,0,1)),
        clip("alien", r(8,15,2,1)),
        clip("death", r(0,10,1,1), r(10,10,2,1)),
    )
    private fun clips(character: String) = when (character) {
        "girl" -> girl; "fatman" -> fatman; "skater" -> skater; "alien" -> alien; else -> worker
    }
    // ARM: LEFT = state 1 (0xa0), RIGHT = state 3 (0xa8), UP = state 5 (0xb0), DOWN = state 7 (0xb8).
    private val idleState = intArrayOf(4,2,6,0)
    fun movement(character: String, direction: Int, moving: Boolean): Clip =
        clips(character)[idleState[direction.coerceIn(0,3)] + if (moving) 1 else 0]
    fun death(character: String): Clip = clips(character)[8]

    // Original creature records 4..11, atlas 19..26.
    private val enemies = mapOf(
        4 to listOf(
            clip("enemy_4", r(16,16,0,1)),
            clip("enemy_4", r(16,23,3,1)),
            clip("enemy_4", r(0,0,0,1)),
            clip("enemy_4", r(0,7,3,1)),
            clip("enemy_4", r(24,24,0,1)),
            clip("enemy_4", r(24,31,3,1)),
            clip("enemy_4", r(24,24,0,1)),
            clip("enemy_4", r(8,15,3,1)),
        ),
        5 to listOf(
            clip("enemy_5", r(16,16,0,1)),
            clip("enemy_5", r(16,23,3,1)),
            clip("enemy_5", r(0,0,0,1)),
            clip("enemy_5", r(0,7,3,1)),
            clip("enemy_5", r(24,24,0,1)),
            clip("enemy_5", r(24,31,3,1)),
            clip("enemy_5", r(8,8,0,1)),
            clip("enemy_5", r(8,15,3,1)),
        ),
        6 to listOf(
            clip("enemy_6", r(16,16,0,1)),
            clip("enemy_6", r(16,23,3,1)),
            clip("enemy_6", r(0,0,0,1)),
            clip("enemy_6", r(0,7,3,1)),
            clip("enemy_6", r(24,24,0,1)),
            clip("enemy_6", r(24,31,3,1)),
            clip("enemy_6", r(8,8,0,1)),
            clip("enemy_6", r(8,15,3,1)),
        ),
        7 to listOf(
            clip("enemy_7", r(16,16,0,1)),
            clip("enemy_7", r(16,23,2,1)),
            clip("enemy_7", r(0,0,0,1)),
            clip("enemy_7", r(0,7,2,1)),
            clip("enemy_7", r(24,24,0,1)),
            clip("enemy_7", r(24,31,2,1)),
            clip("enemy_7", r(8,8,0,1)),
            clip("enemy_7", r(8,15,2,1)),
        ),
        8 to listOf(
            clip("enemy_8", r(16,16,0,1)),
            clip("enemy_8", r(16,23,2,1)),
            clip("enemy_8", r(0,0,0,1)),
            clip("enemy_8", r(0,7,2,1)),
            clip("enemy_8", r(23,23,0,1)),
            clip("enemy_8", r(24,31,2,1)),
            clip("enemy_8", r(8,8,0,1)),
            clip("enemy_8", r(8,15,2,1)),
        ),
        9 to listOf(
            clip("enemy_9", r(16,16,0,1)),
            clip("enemy_9", r(16,23,3,1)),
            clip("enemy_9", r(0,0,0,1)),
            clip("enemy_9", r(0,7,3,1)),
            clip("enemy_9", r(24,24,0,1)),
            clip("enemy_9", r(24,31,3,1)),
            clip("enemy_9", r(8,8,0,1)),
            clip("enemy_9", r(8,15,3,1)),
        ),
        10 to listOf(
            clip("enemy_10", r(8,8,0,1)),
            clip("enemy_10", r(8,11,2,1)),
            clip("enemy_10", r(0,0,0,1)),
            clip("enemy_10", r(0,3,2,1)),
            clip("enemy_10", r(12,12,0,1)),
            clip("enemy_10", r(12,15,2,1)),
            clip("enemy_10", r(4,4,0,1)),
            clip("enemy_10", r(4,7,2,1)),
        ),
        11 to listOf(
            clip("enemy_11", r(8,8,0,1)),
            clip("enemy_11", r(8,11,2,1)),
            clip("enemy_11", r(0,0,0,1)),
            clip("enemy_11", r(0,3,2,1)),
            clip("enemy_11", r(12,12,0,1)),
            clip("enemy_11", r(12,15,2,1)),
            clip("enemy_11", r(4,4,0,1)),
            clip("enemy_11", r(4,7,2,1)),
        ),
    )
    // Some distributions bundle only the earlier, layout-compatible creature atlases.
    // Keep original clip frames, timing and anchors; prefer the exact atlas when supplied.
    private val legacyEnemyAtlas = mapOf(
        "enemy_4" to "worm", "enemy_5" to "worm",
        "enemy_6" to "alien", "enemy_7" to "alien", "enemy_8" to "alien_big",
        "enemy_9" to "alien", "enemy_10" to "beetle", "enemy_11" to "beetle",
    )

    fun enemyAtlas(asset: String, hasAtlas: (String) -> Boolean): String {
        if (hasAtlas(asset)) return asset
        val fallback = legacyEnemyAtlas[asset]
        check(fallback != null && hasAtlas(fallback)) { "Missing creature atlas: $asset" }
        return fallback
    }

    // NPS character record 8, state 8: original atlas 3 (the same atlas used
    // forward for CTF reappearance). Non-frame event 4 is not yet mapped.
    // The other enemies use atlas 2 with a distinct palette mode; keep their
    // existing fallback rather than tinting them with an assumed player palette.
    private val enemyEightDeath = clip("ctf_reappear", r(8,0,1,1))
    fun verifiedEnemyDeath(type: Int): Clip? = if (type == 8) enemyEightDeath else null

    private val enemySpeeds = intArrayOf(179,179,281,307,332,256,128,128)
    fun enemySpeed(type: Int): Float = enemySpeeds[(type.takeIf { it in 4..11 } ?: 7)-4] / 256f * Original.TICKS_PER_SECOND
    // Original renderer 0x1002e768-0x1002e778 subtracts 4 from Y.
    fun enemyYOffset(@Suppress("UNUSED_PARAMETER") type: Int): Float = 4f
    fun enemyController(type: Int): Int = when (type) {
        4,5 -> 2
        8 -> 5
        10,11 -> 4
        else -> 3
    }
    // Original patrol 0x10002e0c-0x10002f2c; previous is the port's current facing.
    fun enemyPatrolDirection(previous: Int, byte: Int, canMove: (Int) -> Boolean): Int {
        val turn = if (byte and 1 != 0) 1 else -1
        var d = if (byte <= 64) (previous + turn + 4) % 4 else previous
        repeat(4) {
            if (canMove(d)) return d
            d = (d + turn + 4) % 4
        }
        return -1
    }
    fun enemyMovement(type: Int, direction: Int, moving: Boolean): Clip =
        enemies.getValue(type.takeIf { it in 4..11 } ?: 7)[idleState[direction.coerceIn(0,3)] + if (moving) 1 else 0]
}
