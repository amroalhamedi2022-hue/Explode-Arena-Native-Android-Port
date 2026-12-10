package it.pryder.explodearena

fun main() {
    testJoystickInput()
    testArcadeHudLayout()
    testFaithfulStageHudLayout()
    val paths = OriginalMenuPaths.paths
    check(paths.map { it.size } == listOf(9,2,2,23,17,15))
    for (path in paths) for (i in path.indices) {
        val c = path[i]
        check(c.at(0.0) == c.p0 && c.at(1.0) == c.p3)
        if (i < path.lastIndex) check(c.p3 == path[i+1].p0)
    }
    check(paths[0][0].at(.5).x == -.625 && paths[0][0].at(.5).y == -13.125)
    val first = MenuMotion.largeFuse(0f,-3,52,false)
    check(first.x == 5 && first.y == 102 && first.alpha == 255)
    check(MenuMotion.largeFuse(5.8f,-3,52,false) == first)
    check(MenuMotion.largeFuse(1f,-3,52,false) != first)
    val a = MenuMotion.smallFuse(0f,0,0); val b = MenuMotion.smallFuse(0f,134,0)
    check(a.x == 36 && b.x-a.x == 134)
    check(MenuMotion.transitionOffset(0f,1) == 176)
    check(MenuMotion.transitionOffset(0f,-1) == -176)
    check(MenuMotion.transitionOffset(.36f,1) == 0)
    check(MenuMotion.transitionOffset(.36f,-1) == 0)
    check(MenuMotion.transitionOffset(0f,0) == 0)
    var last = 176
    var back = -176
    for (i in 0..1000) {
        val seconds = i*.001f
        val dx = MenuMotion.transitionOffset(seconds,1)
        check(dx in 0..last); last = dx
        val bx = MenuMotion.transitionOffset(seconds,-1)
        check(bx in back..0); back = bx
        val p = MenuMotion.largeFuse(i*.01f,-3,52,false)
        check(p.alpha in 0..255 && p.x in 0..70 && p.y in 45..145)
        val q = MenuMotion.largeFuse(i*.01f,-43,39,true)
        check(q.x-p.x == -40 && q.y-p.y == -13)
    }
    println("PASS: six original cubic paths, 68 segments, sampling, continuity, screen offsets, 1001 samples")
    check(MenuMotion.originalBombFrame(1f/32)==1)
    check(MenuMotion.originalBombFrame(1f/32,true)==0 && MenuMotion.originalBombFrame(2f/32,true)==1)
    check(MenuMotion.originalSparkFrame(3f/32,1)==1 && MenuMotion.originalSparkFrame(3f/32)==3)
    println("PASS recovered bomb and spark frame waits for menu003/004")
    val swapped = IntArray(16) { 0xff000000.toInt() }
    swapped[6]=0xff20aaff.toInt();swapped[7]=0xff0875bb.toInt();swapped[8]=0xff084786.toInt()
    for (i in 9..14) swapped[i]=0xffa0f780.toInt()
    check(HeroMenuPalette.tint(0xfffa1600.toInt(),swapped) != 0xfffa1600.toInt())
    check(HeroMenuPalette.tint(0xff17e8ef.toInt(),swapped) != 0xff17e8ef.toInt())
    check(HeroMenuPalette.tint(0xffdaab59.toInt(),swapped) == 0xffdaab59.toInt())
    check(HeroMenuPalette.tint(0xffa8a8a8.toInt(),swapped) == 0xffa8a8a8.toInt())
    check(HeroMenuPalette.tint(0x80eb1100.toInt(),swapped) ushr 24 == 128)
    check(HeroMenuPalette.tint(0x0011ddf0,swapped) == 0x0011ddf0)
    println("PASS: original hero clothing ramps, preserved alpha, skin and neutral pixels")

}
