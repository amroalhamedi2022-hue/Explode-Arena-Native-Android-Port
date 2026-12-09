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
                val game = Game(Assets(fixture.level(),setOf("worm","alien","alien_big","beetle")),
                    if (arcade) Mode.ADVENTURE else Mode.BATTLE, id, "worker", 0,
                    MatchOptions(ctf=mode=="Capture the Flag", cpus=cpus, timeLimit=0,
                        scoreLimit=0, domination=mode=="Domination", lastManStanding=mode=="Last Man Standing"),
                    rnd=Random(id*8+cpus), aiSessionRandom=OriginalRandom(id+100))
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
                cases++
            }
        }
        println("PASS $mode: ${ids.size} bundled maps, $cases roster cases, movement/bombs/draw smoke")
    }
}
