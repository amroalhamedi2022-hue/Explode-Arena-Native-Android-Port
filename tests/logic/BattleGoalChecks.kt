package it.pryder.explodearena

/** Goal-driven regression on actual packaged arenas. Combatants are staged for a deterministic
 * encounter; bombs, damage, scoring, result timing and round reset are production behavior. */
internal fun checkBattleGoal(mapId: Int, level: () -> Level, lms: Boolean) {
    fun newGame() = Game(Assets(level()),Mode.BATTLE,mapId,"worker",0,
        MatchOptions(cpus=ArenaCatalog.maxCpus(mapId),timeLimit=0,winsNeeded=2,scoreLimit=1,lastManStanding=lms),
        aiSessionRandom=OriginalRandom(mapId+200))
    val g=newGame()
    val h=g.human
    val rivals=g.fighters.filter { it.cpu }
    val grid=g.level
    fun tick()=g.update(FixedArenaClock.STEP_SECONDS)
    fun place(f:Fighter,x:Int,y:Int) {
        f.cx=x; f.cy=y; f.tx=x; f.ty=y
        f.x=x*Level.CELL+8f; f.y=y*Level.CELL+8f; f.moving=false
    }
    val (x,y,d)=(0 until grid.gridW*grid.gridH).firstNotNullOfOrNull { i ->
        val x=i%grid.gridW; val y=i/grid.gridW
        if(!g.walkable(x,y)) null else (0..3).firstOrNull { d ->
            g.walkable(x+DX[d],y+DY[d])
        }?.let { Triple(x,y,it) }
    } ?: error("Map $mapId: no open blast lane")
    place(h,x,y)
    h.invulnerable=100f
    h.remote=true
    rivals.forEach {it.thinkT=1_000f; it.invulnerable=100f}
    val targets=if(lms) rivals else rivals.take(1)
    targets.forEachIndexed { index,f ->
        place(f,x+DX[d],y+DY[d])
        f.invulnerable=0f
        h.wantBomb=true; tick()
        check(g.bombs.singleOrNull()?.owner===h) { "Map $mapId: no player bomb" }
        // The Android remote command starts the real blast while the opponent is in the lane.
        // At most one tick of an AI dodge can occur before impact.
        place(f,x+DX[d],y+DY[d])
        f.wantDir=-1
        h.wantDetonate=true;tick()
        check(!f.alive && h.alive) { "Map $mapId: incorrect casualty from game blast" }
        if(index < targets.lastIndex) {
            check(!g.roundConcluded)
            // Allow the previous blast to expire before the next staged encounter.
            repeat(36) { tick() }
            check(g.flames.isEmpty())
        }
    }
    check(g.roundConcluded && g.roundWinner==h.id && g.won && !g.acceptsCommands)
    if(!lms) check(h.kills==1 && h.deaths==0 && h.deathmatchScore==1)
    repeat(180) { if(!g.finished) tick() }
    check(g.finished && g.resultText.isNotBlank())
    val series=RoundSeries()
    check(series.record(g.roundWinner) && !series.record(g.roundWinner))
    check(series.advance(2)==RoundSeries.Continuation.NEXT_ROUND && series.cupsFor(h.id)==1)
    val again=newGame()
    check(!again.roundConcluded && again.bombs.isEmpty() && again.fighters.all{it.alive && it.kills==0 && it.deaths==0})
}

internal fun checkDominationGoal(mapId:Int, level:()->Level) {
    val g=Game(Assets(level()),Mode.BATTLE,mapId,"worker",0,
        MatchOptions(cpus=ArenaCatalog.maxCpus(mapId),timeLimit=0,domination=true,dominationLimit=3),
        aiSessionRandom=OriginalRandom(mapId+201))
    val h=g.human
    val station=g.spinners.first()
    // Stage contact with a real map station, not a prefilled owner or score.
    val reserve=(0 until g.level.gridW*g.level.gridH).first { i ->
        val x=i%g.level.gridW; val y=i/g.level.gridW
        g.walkable(x,y) && g.spinners.none {it.cx==x && it.cy==y}
    }
    fun place(f:Fighter,x:Int,y:Int) {
        f.cx=x; f.cy=y; f.tx=x; f.ty=y
        f.x=x*Level.CELL+8f; f.y=y*Level.CELL+8f; f.moving=false
    }
    g.fighters.filter {it.cpu}.forEach {
        it.thinkT=1_000f
        place(it,reserve%g.level.gridW,reserve/g.level.gridW)
    }
    place(h,station.cx,station.cy)
    repeat(15) { g.update(FixedArenaClock.STEP_SECONDS) }
    check(station.owner===h && h.dominationScore==0 && !g.roundConcluded)
    g.update(FixedArenaClock.STEP_SECONDS)
    check(h.dominationScore==1)
    repeat(32) { g.update(FixedArenaClock.STEP_SECONDS) }
    check(h.dominationScore==3 && g.roundConcluded && g.roundWinner==h.team && g.won)
    repeat(100) { g.update(FixedArenaClock.STEP_SECONDS) }
    check(g.finished && h.dominationScore==3)
}
