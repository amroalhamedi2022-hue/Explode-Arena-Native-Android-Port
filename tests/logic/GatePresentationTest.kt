package it.pryder.explodearena

import android.graphics.Canvas
import android.graphics.Paint

/** Real Game.draw/app update path, with a recording graphics stub and both map orientations. */
internal fun checkGatePresentation() {
    for (horizontal in listOf(true, false)) {
        val cx = 4
        val cy = 4
        val spawnX = if (horizontal) cx else cx - 1
        val spawnY = if (horizontal) cy + 1 else cy
        val level = Level(listOf(obj(63, spawnX, spawnY), obj(69, cx, cy, 3)))
        if (horizontal) level.setCell(cx - 1, cy, Level.WALL)
        else level.setCell(cx, cy - 1, Level.WALL)
        val assets = Assets(level)
        val game = Game(assets, Mode.ADVENTURE, 0, "worker", 0)
        val gate = game.doors.single()
        check(gate.horizontal == horizontal)

        fun frame(): Int {
            val canvas = Canvas()
            game.draw(canvas, Paint())
            val name = if (horizontal) "door_h" else "door_v"
            val sample = canvas.spriteSamples.single { it.name == name }
            check(sample.x == cx*16+8f && sample.y == cy*16+8f)
            return sample.frame
        }

        val hero = game.human
        hero.keys += 1   // wrong key must not change collision or art
        hero.wantDir = if (horizontal) UP else RIGHT
        repeat(5) { game.update(1f/32f) }
        check(!gate.open && !hero.moving && hero.cx == spawnX && hero.cy == spawnY && frame() == 0)
        check("door_open" !in assets.playedSounds)

        hero.keys += 3
        game.update(1f/32f)
        check(gate.open && hero.moving && frame() == 0)
        repeat(3) { game.update(1f/32f) }  // 4 ticks = the second visual pose
        check(frame() == 1)
        repeat(4) { game.update(1f/32f) }  // 8 ticks = stable open pose
        check(frame() == 2 && hero.cx == cx && hero.cy == cy)
        hero.wantDir = -1
        repeat(10) { game.update(1f/32f) }
        check(frame() == 2 && 3 in hero.keys && assets.playedSounds.count { it == "door_open" } == 1)
    }
    println("PASS horizontal and vertical renderer poses 0/1/2 preserve keyed collision, anchor, and timing")
}
