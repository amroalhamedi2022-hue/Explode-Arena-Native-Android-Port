package it.pryder.explodearena

import kotlin.math.abs
import kotlin.random.Random

/** Deterministic selection; the production bomb and drop code create the pickups. */
internal class Stage01RewardRolls : Random() {
    private var pending: Int? = null
    fun request(record: Int) {
        check(pending == null)
        pending = record
    }
    override fun nextBits(bitCount: Int) = error("Unexpected bit-level loot draw")
    override fun nextInt(until: Int): Int {
        if (until == 65536) return if (pending == null) until-1 else 0
        check(until == Original.playableBonusWeight(true))
        val record = checkNotNull(pending)
        pending = null
        return (0 until until).first { Original.playableBonusRecord(it, true) == record }
    }
}

internal object Stage01RewardDriver {
    enum class Frame { Icons, Remote, Kicked, RemoteBlast, LettersBefore, LettersAfter }
    fun drive(game: Game, rolls: Stage01RewardRolls,
              advance: () -> Unit = { game.update(FixedArenaClock.STEP_SECONDS) },
              detonate: () -> Unit = { game.human.wantDetonate = true },
              capture: (Frame) -> Unit = {}) {
        val h = game.human
        val map = game.level
        fun at() = h.cx to h.cy
        fun nei(p: Pair<Int,Int>, d: Int) = p.first+DX[d] to p.second+DY[d]
        fun waitFor(n: Int, what: String, done: () -> Boolean) {
            repeat(n) { if (done()) return; advance() }
            check(done()) { "No $what in $n ticks" }
        }
        fun walk(d: Int, useBomb: Boolean = false) {
            check(h.alive && !h.moving)
            val to = nei(at(),d)
            h.wantBomb = useBomb; h.wantDir = d
            advance(); h.wantDir = -1
            waitFor(25,"input tile $to") { !h.moving || !h.alive }
            check(h.alive && at()==to) { "Failed to walk to $to from controlled input" }
        }
        fun paths(start: Pair<Int,Int>, avoid: Set<Pair<Int,Int>> = emptySet()): Map<Pair<Int,Int>,List<Int>> {
            val p = mutableMapOf(start to emptyList<Int>())
            val q = ArrayDeque(listOf(start))
            while (q.isNotEmpty()) {
                val v=q.removeFirst()
                for (d in 0..3) {
                    val n=nei(v,d)
                    if(n in p || n in avoid || !game.walkable(n.first,n.second)) continue
                    p[n]=p.getValue(v)+d; q+=n
                }
            }
            return p
        }
        fun drop(record: Int): Bonus {
            data class Site(val target: Pair<Int,Int>, val approach: List<Int>, val retreat: List<Int>)
            val used = game.bonuses.map { it.cx to it.cy }.toSet()
            val sites = paths(at(), used).mapNotNull { (p,approach) ->
                val hits = (0..3).map { nei(p,it) }.filter { map.cell(it.first,it.second)==Level.BRICK }
                if (hits.size != 1 || hits[0] in used || p in used || (0..3).any { nei(p,it) in used }) return@mapNotNull null
                val retreat = paths(p, used).entries.firstOrNull { (n,path) ->
                    path.size==2 && (abs(p.first-n.first)+abs(p.second-n.second)>h.range ||
                        p.first!=n.first && p.second!=n.second)
                }?.value ?: return@mapNotNull null
                Site(hits[0],approach,retreat)
            }
            val s=sites.minByOrNull { it.approach.size } ?: error("No single-brick reward sightline")
            s.approach.forEach { walk(it) }
            check(game.bombs.isEmpty())
            rolls.request(record)
            s.retreat.forEachIndexed { i,d -> walk(d,i==0) }
            val planted=game.bombs.single()
            if(planted.remote) h.wantDetonate=true
            waitFor(90,"brick explosion and settled loot") { game.bombs.isEmpty() && game.flames.isEmpty() }
            check(h.alive && map.cell(s.target.first,s.target.second)==Level.FREE)
            val prize=game.bonuses.single { it.cx==s.target.first && it.cy==s.target.second }
            check(prize.type==Original.bonusType(record) && prize.hidden<=0f)
            return prize
        }
        fun collect(prize: Bonus) {
            paths(at(), game.bonuses.filter { it !== prize }.map { it.cx to it.cy }.toSet()).getValue(prize.cx to prize.cy).forEach { walk(it) }
            check(prize !in game.bonuses)
        }
        check(h.lives==5 && game.aliens.isEmpty())
        // Lose a life using the natural fuse so completing LIFE can be verified at 4→5.
        h.wantBomb=true; advance()
        waitFor(55,"own-bomb knockout") { !h.alive }
        check(h.lives==4)
        waitFor(160,"respawn and flame cleanup") { h.alive && game.flames.isEmpty() && h.invulnerable<=0f }
        for (i in 0..3) {
            val letter=drop(12+i)
            check(letter.letter==i)
            if (i==3) capture(Frame.LettersBefore)
            collect(letter)
            if (i<3) check(h.lives==4 && h.letters.count { it }==i+1)
        }
        check(h.lives==5 && h.letters.none { it })
        capture(Frame.LettersAfter)
        val kick=drop(3)
        val remote=drop(2)
        check(kick in game.bonuses && remote in game.bonuses)
        capture(Frame.Icons)
        collect(kick); collect(remote)
        check(h.kick && h.remote)
        // Choose a visible three-tile line for planting and for a genuine kick input.
        data class Run(val path: List<Int>,val d: Int)
        val line=paths(at()).entries.asSequence().filter { it.value.size<=7 }.mapNotNull { (p,path) ->
            (0..3).firstOrNull { d ->
                val behind=nei(p,(d+2)%4); val ahead=nei(p,d); val end=nei(ahead,d)
                listOf(behind,ahead,end).all { game.walkable(it.first,it.second) }
            }?.let { Run(path,it) }
        }.first()
        line.path.forEach { walk(it) }
        walk((line.d+2)%4,useBomb=true)
        val bomb=game.bombs.single()
        check(bomb.remote && bomb.timer.isInfinite())
        repeat(60) { advance() }
        check(game.bombs.single()===bomb && bomb.timer.isInfinite())
        capture(Frame.Remote)
        h.wantDir=line.d; advance(); h.wantDir=-1
        check(bomb.slideDir==line.d && bomb.slideProgress>0f)
        capture(Frame.Kicked)
        // Stop next to the starting tile only after the bomb moves beyond range.
        waitFor(16,"rolling bomb moves away") { abs(bomb.cx-h.cx)+abs(bomb.cy-h.cy)>=2 }
        detonate(); advance()
        check(h.alive && game.bombs.isEmpty() && game.flames.any { it.owner===h })
        capture(Frame.RemoteBlast)
    }
}
