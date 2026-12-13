package it.pryder.explodearena

import java.io.File
import kotlin.random.Random

private data class MapFixture(
    val id: Int, val width: Int, val height: Int, val chance: Int,
    val grid: IntArray, val objects: List<Obj>,
) {
    fun level() = Level(objects, width, height, chance).also { grid.copyInto(it.grid) }
}

internal fun testBundledMaps(path: String) {
    val maps = File(path).bufferedReader().use { reader ->
        fun numbers(line: String) = line.split(' ').map(String::toInt)
        buildMap<Int, MapFixture> {
            while (true) {
                val line = reader.readLine() ?: break
                val (id,w,h,chance,n) = numbers(line)
                val grid = numbers(reader.readLine()).toIntArray()
                check(grid.size == w*h)
                val objects = List(n) {
                    val v = numbers(reader.readLine())
                    Obj(v[0],v[1],v[2],v[3],v[4]!=0,v[5],v[6],v[7],v[8],v[9]!=0)
                }
                check(put(id,MapFixture(id,w,h,chance,grid,objects)) == null)
            }
        }
    }
    check(maps.keys == (ArenaCatalog.adventure + ArenaCatalog.battle).toSet())
    var gates = 0
    var sideExits = 0
    for (id in ArenaCatalog.adventure) {
        val level = maps.getValue(id).level()
        val game = Game(Assets(level), Mode.ADVENTURE, id, "worker", 0)
        val canvas = android.graphics.Canvas()
        game.draw(canvas, android.graphics.Paint())
        fun wall(x: Int, y: Int) = x in 0 until level.gridW && y in 0 until level.gridH &&
            level.cell(x, y) == Level.WALL
        for (door in level.objects.filter { it.kind == 69 }) {
            val x = door.cx
            val y = door.cy
            val across = wall(x - 1, y) && wall(x + 1, y)
            val along = wall(x, y - 1) && wall(x, y + 1)
            check(across xor along) { "Ambiguous gate $id ($x,$y)" }
            val sprite = if (across) "door_h" else "door_v"
            check(canvas.spriteSamples.count {
                it.name == sprite && it.x == x * 16 + 8f && it.y == y * 16 + 8f
            } == 1) { "Wrong gate position or orientation $id ($x,$y)" }
            if (x == 0 || x == level.gridW - 1) sideExits++
            gates++
        }
    }
    check(gates == 46 && sideExits == 7)
    println("PASS $gates adventure gates including $sideExits side exits")

    run {
        val rolls = Stage01RewardRolls()
        val g = Game(Assets(maps.getValue(0).level()), Mode.ADVENTURE, 0, "worker", 0,
            bonusRandom = rolls)
        g.aliens.clear()
        val frames = mutableListOf<Stage01RewardDriver.Frame>()
        Stage01RewardDriver.drive(g, rolls) { frames += it }
        check(frames == listOf(Stage01RewardDriver.Frame.LettersBefore, Stage01RewardDriver.Frame.LettersAfter,
            Stage01RewardDriver.Frame.Icons, Stage01RewardDriver.Frame.Remote,
            Stage01RewardDriver.Frame.Kicked, Stage01RewardDriver.Frame.RemoteBlast))
        for (remote in listOf(false,true)) for (sliding in listOf(false,true)) {
            val ordinary = if(sliding) DeployedBombLook.ROLLING else if(remote) DeployedBombLook.REMOTE else DeployedBombLook.FUSE
            check(DeployedBombLook.select(remote,sliding,false)==ordinary)
            check(DeployedBombLook.select(remote,sliding,true)==if(remote) DeployedBombLook.REMOTE else ordinary)
        }
        println("PASS Stage 1 six brick drops, LIFE recovery, active remote marker while rolling, preserved stock routing and detonation")
    }

    run {
        val noDrops = object : Random() {
            override fun nextBits(bitCount: Int) = if (bitCount == 0) 0 else -1 ushr (32 - bitCount)
        }
        val g = Game(Assets(maps.getValue(0).level()), Mode.ADVENTURE, 0, "worker", 0,
            bonusRandom = noDrops, aiSessionRandom = OriginalRandom(Stage01CombatDriver.SEED))
        val trace = mutableListOf<Stage01CombatDriver.Frame>()
        val result = Stage01CombatDriver.drive(g) { trace += it }
        check(trace == Stage01CombatDriver.Frame.entries && result.naturalFuseTicks == 29)
        check(g.assets.playedSounds.count { it == "alien_death" } == 1)
        check(g.assets.playedSounds.count { it == "hero_respawn" } == 1)
        println("PASS Stage 1 visual encounter: four original crawler spawns, real defeat, KO and respawn")
    }


    run {
        val noDrops = object : Random() {
            override fun nextBits(bitCount: Int) = if (bitCount == 0) 0 else -1 ushr (32 - bitCount)
        }
        val g = Game(Assets(maps.getValue(0).level()), Mode.ADVENTURE, 0, "worker", 0,
            bonusRandom = noDrops, aiSessionRandom = OriginalRandom(Stage01CombatDriver.SEED))
        fun advance() = g.update(FixedArenaClock.STEP_SECONDS)
        Stage01CombatDriver.drive(g, ::advance)
        repeat(94) { advance() }
        check(g.human.alive && g.human.lives == 4)
        val checkpoints = mutableListOf<StageRouteFrame>()
        driveStage01RouteWithEnemies(g, ::advance) { checkpoints += it }
        check(g.won && g.finished && g.keyItems.all { it.taken } && g.doors.all { it.open })
        check(checkpoints == StageRouteFrame.entries)
        check(g.human.lives in 1..4 && g.aliens.size == 3)
        println("PASS Stage 1 natural combat, respawn, both keys and gates, and exit in one seeded run")
    }

    for (fixture in maps.values) {
        fun detonationTicks(reverse: Boolean, remote: Boolean): List<Int> {
            val props = Assets(fixture.level(),setOf("worm","alien","alien_big","beetle"))
            val game = Game(props,if (fixture.id < 18) Mode.ADVENTURE else Mode.BATTLE,
                fixture.id,"worker",0,MatchOptions(cpus=ArenaCatalog.maxCpus(fixture.id), scoreLimit=0))
            game.fighters.forEach { it.thinkT=1000f; it.invulnerable=100f }
            val owner = game.human
            val edge = (0 until fixture.width*fixture.height).sortedBy { pos ->
                kotlin.math.abs(pos%fixture.width-owner.cx) + kotlin.math.abs(pos/fixture.width-owner.cy)
            }.firstNotNullOfOrNull { pos ->
                val x = pos%fixture.width; val y = pos/fixture.width
                if (!game.walkable(x,y)) null else (0..3).firstOrNull { d ->
                    game.walkable(x+DX[d],y+DY[d])
                }?.let { d -> listOf(x,y,x+DX[d],y+DY[d]) }
            } ?: error("Map ${fixture.id}: no open adjacent cells")
            val (x,y,xx,yy) = edge
            val first = Bomb(x,y,owner,1).also { it.timer=0f }
            owner.remote=remote
            val second = Bomb(xx,yy,owner,1)
            owner.activeBombs=2
            game.bombs += if (reverse) listOf(second,first) else listOf(first,second)
            val hits=mutableListOf<Int>()
            repeat(5) { frame ->
                val before=props.playedSounds.count { it=="bomb_explode2" }
                game.update(FixedArenaClock.STEP_SECONDS)
                val after=props.playedSounds.count { it=="bomb_explode2" }
                repeat(after-before) { hits+=frame+1 }
            }
            check(game.bombs.isEmpty() && owner.activeBombs==0) { "Map ${fixture.id}: bombs not resolved" }
            return hits
        }
        val expected=listOf(1,3)
        for (remote in listOf(false,true)) for (reverse in listOf(false,true)) {
            val actual=detonationTicks(reverse,remote)
            check(actual==expected) { "Map ${fixture.id} chain ticks $actual vs $expected; reverse=$reverse, remote=$remote" }
        }
    }
    println("PASS 164 chain cases across 41 bundled maps keep the same delay regardless of bomb order or remote fuse")

    var deathMaps = 0
    var creatureDeaths = 0
    for (fixture in maps.values.filter { it.id in ArenaCatalog.adventure }) {
        val game = Game(Assets(fixture.level()), Mode.ADVENTURE, fixture.id, "worker", 0,
            rnd = Random(fixture.id))
        val enemies = game.aliens.filter { it.creatureType == 8 }
        if (enemies.isEmpty()) continue
        deathMaps++
        creatureDeaths += enemies.size
        game.human.invulnerable = 100f
        for (enemy in enemies) game.flames += Flame(enemy.cellX, enemy.cellY, "flame_center", game.human)
        game.update(FixedArenaClock.STEP_SECONDS)
        check(enemies.none { it.alive } && game.aliens.none { it.creatureType == 8 })
        val deaths = game.effects.filter { it.anim.name == "ctf_reappear" }
        check(deaths.size == enemies.size && deaths.all { it.frame == 8 && !it.complete }) {
            "Map ${fixture.id}: missing original Arcade death frames"
        }
        repeat(18) { game.update(FixedArenaClock.STEP_SECONDS) }
        check(game.effects.none { it in deaths })
    }
    check(deathMaps == 4 && creatureDeaths == 12)
    println("PASS $creatureDeaths type 8 creature deaths use atlas 3 on all $deathMaps bundled Arcade maps that spawn them")

    val campaign = ArcadeProgress(ArenaCatalog.adventure.size)
    var walked = 0
    var blasted = 0
    for ((index, id) in ArenaCatalog.adventure.withIndex()) {
        val (steps, bombs) = checkArcadeCampaignLevel(id, maps.getValue(id).level())
        walked += steps
        blasted += bombs
        check(campaign.recordOutcome(index, true))
    }
    check(campaign.complete && ArcadeProgress(ArenaCatalog.adventure.size, campaign.completedMask).complete)
    println("PASS Arcade complete campaign: 18 bundled maps, $walked walked tiles, $blasted detonations, real keys, doors, exits and persisted completion model")

    val ctfDetonations = ArenaCatalog.ctf.map { id -> checkCtfPlaythrough(id, maps.getValue(id)::level) }
    check(ctfDetonations.count { it > 0 } >= 10)
    println("PASS CTF played through ${ctfDetonations.size} bundled maps: real movement, ${ctfDetonations.sum()} brick-clearing detonations, pickups, deliveries and winner results")

    for (id in ArenaCatalog.battle) {
        checkBattleGoal(id,maps.getValue(id)::level,lms=false)
        checkBattleGoal(id,maps.getValue(id)::level,lms=true)
    }
    println("PASS goal-driven Deathmatch and Last Man Standing: 46 packaged-arena cases without a time limit")
    for (id in ArenaCatalog.domination) checkDominationGoal(id,maps.getValue(id)::level)
    println("PASS goal-driven Domination: 17 real maps, capture and exact 16-tick scores to a frozen result")

    val modes = linkedMapOf(
        "Arcade" to ArenaCatalog.adventure,
        "Deathmatch" to ArenaCatalog.battle,
        "Last Man Standing" to ArenaCatalog.battle,
        "Domination" to ArenaCatalog.domination,
        "Capture the Flag" to ArenaCatalog.ctf,
    )
    for ((mode, ids) in modes) {
        var cases = 0
        for (id in ids) {
            val fixture = maps.getValue(id)
            val arcade = mode == "Arcade"
            val maxCpus = ArenaCatalog.maxCpus(id)
            val populations = if (mode == "Deathmatch" && maxCpus > 1) listOf(1,maxCpus) else listOf(maxCpus)
            for (cpus in populations) {
                val context = "$mode map $id, $cpus CPU"
                fun newGame() = Game(Assets(fixture.level(),setOf("worm","alien","alien_big","beetle")),
                    if (arcade) Mode.ADVENTURE else Mode.BATTLE, id, "worker", 0,
                    MatchOptions(ctf=mode=="Capture the Flag", cpus=cpus, timeLimit=2, winsNeeded=2,
                        scoreLimit=0, domination=mode=="Domination", lastManStanding=mode=="Last Man Standing"),
                    rnd=Random(id*8+cpus), aiSessionRandom=OriginalRandom(id+100))
                val game = newGame()
                check(game.fighters.size == if (arcade) 1 else 1+cpus) { "$context: incorrect roster" }
                check(game.fighters.map { it.cx to it.cy }.toSet().size == game.fighters.size) { "$context: overlapping starts" }
                check(game.fighters.all { game.level.cell(it.cx,it.cy)==Level.FREE }) { "$context: blocked start" }
                if (game.ctf) check(game.bases.map { it.team }.sorted()==listOf(0,1)) { "$context: missing or duplicate flag" }
                game.human.wantBomb = true
                repeat(96) { tick ->
                    game.human.wantDir = ((tick/12)+id)%4
                    game.update(1f/32f)
                    check(game.fighters.all { it.x.isFinite() && it.y.isFinite() && it.activeBombs>=0 }) {
                        "$context: invalid actor/bomb state"
                    }
                }
                check(game.assets.playedSounds.contains("bomb_place")) { "$context: initial bomb placement not observed" }
                check(game.assets.playedSounds.contains("bomb_explode2")) { "$context: no audible detonation observed" }
                // Exercise the production draw dispatch with the JVM canvas stub, not Android pixels.
                game.draw(android.graphics.Canvas(),android.graphics.Paint())
                val result = if (arcade) {
                    // Execute the exit rule on the packaged level, not a walkthrough of its maze.
                    newGame().also { adventure ->
                        val exit = adventure.doors.single { it.exit }
                        exit.open=true
                        adventure.human.apply {
                            cx=exit.cx; cy=exit.cy; tx=cx; ty=cy
                            x=cx*Level.CELL+8f; y=cy*Level.CELL+8f; invulnerable=100f
                        }
                        adventure.update(1f/32f)
                    }
                } else game
                repeat(180) { if (!result.finished) result.update(1f/32f) }
                check(result.finished && result.resultText.isNotBlank() && !result.acceptsCommands) {
                    "$context: match never reached a stable result"
                }
                val frozenTime = result.time
                val winner = result.roundWinner
                result.update(1f/32f)
                check(result.time == frozenTime && result.roundWinner == winner) { "$context: verdict mutated" }
                if (arcade) {
                    check(result.won) { "$context: exit did not complete the level" }
                } else {
                    val series = RoundSeries()
                    check(series.record(winner) && !series.record(winner)) { "$context: duplicated result" }
                    val nextRound = newGame()
                    check(series.advance(2) == RoundSeries.Continuation.NEXT_ROUND && series.round == 2)
                    check(!nextRound.roundConcluded && nextRound.time == 0f && nextRound.bombs.isEmpty()
                        && nextRound.captures.sum() == 0 && nextRound.fighters.all { it.kills==0 && it.deaths==0 && it.dominationScore==0 }) {
                        "$context: new round inherited prior arena state"
                    }
                    val winningSeries = RoundSeries()
                    val winnerId = if (winner >= 0) winner else 0
                    check(winningSeries.record(winnerId))
                    check(winningSeries.advance(1)==RoundSeries.Continuation.REMATCH)
                    check(winningSeries.round==1 && winningSeries.champion(1)==null)
                }
                cases++
            }
        }
        println("PASS $mode: ${ids.size} bundled maps, $cases roster cases, movement, bombs, result and restart setup")
    }
}
