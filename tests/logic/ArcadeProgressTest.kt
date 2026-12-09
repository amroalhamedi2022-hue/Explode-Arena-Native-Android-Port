package it.pryder.explodearena

internal fun testArcadeProgress() {
    val count = ArenaCatalog.adventure.size
    val progress = ArcadeProgress(count)
    check(progress.completedCount == 0 && progress.suggestedIndex() == 0 && !progress.complete)
    check(!progress.recordOutcome(0,false) && !progress.recordOutcome(-1,true) && !progress.recordOutcome(count,true))
    check(progress.recordOutcome(0,true) && !progress.recordOutcome(0,true))
    check(progress.recordOutcome(4,true) && progress.isCleared(4))
    check(progress.suggestedIndex()==1 && progress.completedCount==2)
    val restored=ArcadeProgress(count,progress.completedMask or (1 shl 29))
    check(restored.completedMask==progress.completedMask && restored.isCleared(0) && restored.isCleared(4))
    check(!ArcadeProgress(count,-1).complete)
    check(restored.continuation(0,false)==ArcadeProgress.Continuation.RETRY)
    check(restored.continuation(0,true)==ArcadeProgress.Continuation.NEXT_LEVEL)
    check(restored.continuation(count-1,true)==ArcadeProgress.Continuation.LEVEL_SELECT)
    check(restored.recordOutcome(count-1,true) && !restored.complete)
    for (i in 0 until count-1) restored.recordOutcome(i,true)
    check(restored.complete && restored.completedCount==count && restored.suggestedIndex()==count-1)
    check(restored.continuation(count-2,true,true)==ArcadeProgress.Continuation.LEVEL_SELECT)
    check(ArcadeProgress(count,restored.completedMask).complete)
    println("PASS Arcade saves distinct clears, restores partial progress and never wraps the final clear")

    check(ArcadeStageLayout.MAX_STAGES == count)
    val cards = (0 until count).map(ArcadeStageLayout::card)
    for (card in cards) {
        check(card.left > 0 && card.right < 176 && card.top > 36 && card.bottom < 190)
        // Include both corners and center; no touch in one stage can select another.
        for (x in listOf(card.left + .5f, card.centerX, card.right - .5f)) {
            for (y in listOf(card.top + .5f, (card.top + card.bottom) * .5f, card.bottom - .5f)) {
                check(cards.single { it.contains(x, y) }.index == card.index)
            }
        }
    }
    check(cards.none { it.contains(30f, 197f) })
    println("PASS all 18 Arcade stage cards have separate hit targets and leave Back available")

    // Actual player input drives the key-door-victory flow, no injected victory.
    val assets=Assets(Level(listOf(obj(63,2,2),obj(68,3,2,1),obj(69,4,2,1,true))))
    val game=Game(assets,Mode.ADVENTURE,0,"worker",0)
    game.human.wantDir=RIGHT
    repeat(8){ game.update(FixedArenaClock.STEP_SECONDS) }
    check(1 in game.human.keys && !game.doors.single().open)
    game.update(FixedArenaClock.STEP_SECONDS)
    check(game.doors.single().open && game.human.moving)
    repeat(7){ game.update(FixedArenaClock.STEP_SECONDS) }
    check(game.roundConcluded && game.won && !game.finished)
    repeat(48){ game.update(FixedArenaClock.STEP_SECONDS) }
    check(game.finished && game.won && game.resultText.isNotBlank())
    check(assets.playedSounds == listOf("key_collect","door_open"))
    check(ArcadeProgress(count).recordOutcome(0,game.won))
    println("PASS directional input collects the Arcade key, opens the exit and reaches a saveable result")
}
