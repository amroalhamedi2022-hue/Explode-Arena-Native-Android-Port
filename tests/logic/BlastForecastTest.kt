package it.pryder.explodearena

import kotlin.random.Random

internal fun testBlastForecast() {
    val delay=.05f
    fun reference(n:Int, sources:List<BlastForecast.Source>, live:IntArray): FloatArray {
        val times=sources.map { it.fuseSeconds.coerceAtLeast(0f) }.toFloatArray()
        repeat(times.size) {
            for (i in sources.indices) for (j in sources.indices)
                if (i!=j && sources[j].cell in sources[i].hits) times[j]=minOf(times[j],times[i]+delay)
        }
        val result=FloatArray(n) { Float.POSITIVE_INFINITY }
        for(cell in live) result[cell]=0f
        for ((i,source) in sources.withIndex()) for (cell in source.hits)
            result[cell]=minOf(result[cell],times[i])
        return result
    }

    val example=listOf(
        BlastForecast.Source(0,.1f,setOf(0,1)),
        BlastForecast.Source(1,Float.POSITIVE_INFINITY,setOf(1,2,4)),
        BlastForecast.Source(2,Float.POSITIVE_INFINITY,setOf(2,3)),
        BlastForecast.Source(5,Float.POSITIVE_INFINITY,setOf(5,6)),
    )
    val first=BlastForecast.predict(8,example,intArrayOf(4),delay)
    check(first.deadlines.contentEquals(reference(8,example,intArrayOf(4))))
    check(first.deadlines[3].isFinite() && first.deadlines[4]==0f)
    check(first.threatened[6] && first.deadlines[6].isInfinite() && !first.threatened[7])
    check(first.bombCells[5] && !first.bombCells[6] && first.activeFlames[4])
    println("PASS AI separates immediate flames, chained remote deadlines and untimed remote risk")

    val rng=Random(304)
    repeat(120) {
        val n=37; val count=rng.nextInt(1,30)
        val sources=List(count) {
            val cell=rng.nextInt(n)
            val hits=(List(rng.nextInt(1,10)) { rng.nextInt(n) }+cell).toSet()
            val fuse=if(rng.nextInt(3)==0) Float.POSITIVE_INFINITY else rng.nextInt(-2,18)/32f
            BlastForecast.Source(cell,fuse,hits)
        }
        val live=IntArray(rng.nextInt(0,5)){rng.nextInt(n)}
        val g=BlastForecast.predict(n,sources,live,delay)
        check(g.deadlines.contentEquals(reference(n,sources,live)))
        check(g.deadlines.contentEquals(BlastForecast.predict(n,sources.asReversed(),live,delay).deadlines))
        check((0 until n).all { i ->
            g.bombCells[i]==sources.any { it.cell==i } &&
                g.activeFlames[i]==(i in live) &&
                g.threatened[i]==(i in live || sources.any { i in it.hits })
        })
    }
    println("PASS 120 generated blast graphs exactly match exhaustive prior outcomes, even in reverse order")

    // Overlapping and remote-heavy long chain; only cell-indexed adjacency is needed.
    val count=192
    val stress=List(count) { i ->
        BlastForecast.Source(i,if(i==0) 0f else Float.POSITIVE_INFINITY,
            if(i<count-1) setOf(i,i+1) else setOf(i))
    }
    val last=BlastForecast.predict(count,stress.asReversed(),intArrayOf(),delay)
    // Its tile is hit by the penultimate source, before the last fuse resolves.
    var horizon=0f; repeat(count-2){horizon+=delay}
    check(last.deadlines.last()==horizon && last.threatened.all { it } && last.bombCells.all { it })
    println("PASS 192-bomb chained forecast converges with one initial timed fuse")
}
