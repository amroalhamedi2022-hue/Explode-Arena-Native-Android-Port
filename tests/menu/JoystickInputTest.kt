package it.pryder.explodearena

import kotlin.math.hypot

internal fun testJoystickInput() {
    val pose = TouchPoint(200f, 400f, 100f)
    val stick = JoystickInput()
    fun move(dx: Float, dy: Float) = check(stick.move(7, pose.x + dx, pose.y + dy, pose))
    check(!stick.capture(4, 323f, 400f, pose))
    check(stick.capture(7, 200f, 400f, pose) && stick.direction == null)
    check(stick.activePointer == 7 && stick.knobX == 0f && stick.knobY == 0f)
    check(!stick.capture(8, 200f, 400f, pose))
    check(!stick.move(8, 90f, 400f, pose))
    check(!stick.release(8) && stick.activePointer == 7)
    println("PASS: joystick captures only one pointer; a second action finger cannot take over or release it")

    move(19f, 0f); check(stick.direction == null)
    move(24f, 0f); check(stick.direction == StickDirection.RIGHT)
    move(19f, 0f); check(stick.direction == StickDirection.RIGHT)
    move(15f, 0f); check(stick.direction == null)
    move(30f, 0f); check(stick.direction == StickDirection.RIGHT)
    move(39f, 42f); check(stick.direction == StickDirection.RIGHT)
    move(39f, 51f); check(stick.direction == StickDirection.DOWN)
    move(42f, 39f); check(stick.direction == StickDirection.DOWN)
    move(51f, 39f); check(stick.direction == StickDirection.RIGHT)
    move(-70f, 10f); check(stick.direction == StickDirection.LEFT)
    move(0f, -74f); check(stick.direction == StickDirection.UP)
    println("PASS: center deadzone gates activation/release and near-diagonal swipes avoid axis chatter")

    move(300f, -300f)
    check(stick.knobX > 0f && stick.knobY < 0f && hypot(stick.knobX, stick.knobY) in .509f.. .511f)
    check(stick.release(7) && stick.direction == null && stick.activePointer == -1)
    check(stick.knobX == 0f && stick.knobY == 0f && !stick.move(7, 310f, 400f, pose))
    check(stick.capture(7, 110f, 400f, pose) && stick.direction == StickDirection.LEFT)
    stick.reset()
    check(stick.direction == null && stick.activePointer == -1 && stick.knobX == 0f)
    println("PASS: cap follows the gesture within its throw and recenters on release or reset")

    val sizes = listOf(320 to 640, 360 to 800, 411 to 890, 900 to 1440, 1250 to 2000, 1920 to 1080, 1920 to 480)
    for ((w, h) in sizes) {
        val top = (h * .64f).toInt().toFloat()
        val controls = TouchControls.forSurface(w.toFloat(), h.toFloat(), top)
        val hitR = controls.stick.radius * TouchControls.STICK_HIT_MARGIN
        val bombHitR = controls.bomb.radius * TouchControls.BOMB_HIT_MARGIN
        check(controls.stick.radius > 0f && controls.bomb.radius > 0f)
        check(controls.stick.x - hitR >= 0f && controls.stick.x + hitR < w * .49f)
        check(controls.bomb.x - bombHitR > controls.stick.x + hitR && controls.bomb.x + bombHitR <= w)
        check(controls.stick.y - hitR > top && controls.stick.y + hitR < h)
        check(controls.bomb.y - bombHitR > top && controls.bomb.y + bombHitR < h)
    }
    println("PASS: joystick and bomb hit zones fit phone/tablet control strips and leave the detonate area free")
}
