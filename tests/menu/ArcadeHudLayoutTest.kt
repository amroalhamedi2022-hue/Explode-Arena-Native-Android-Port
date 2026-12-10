package it.pryder.explodearena

internal fun testArcadeHudLayout() {
    val sizes = listOf(240 to 320, 320 to 480, 360 to 640, 393 to 873, 540 to 960,
        720 to 1280, 800 to 1280, 1600 to 2560, 1280 to 800, 1920 to 1080)
    var modern = 0
    var fallback = 0
    for ((wi, hi) in sizes) {
        val w = wi.toFloat(); val h = hi.toFloat(); val top = (hi*.64f).toInt().toFloat()
        val controls = TouchControls.forSurface(w,h,top)
        for (remote in listOf(false,true)) {
            val layout = ArcadeHudLayout.create(w,h,top,remote)
            if (layout == null) { fallback++; continue }
            modern++
            val all = listOf(layout.lives,layout.keys,layout.score,layout.menu,layout.life,layout.bombs,layout.range,layout.speed)
            check(layout.bottom < controls.stick.y-controls.stick.radius)
            if (remote) {
                val remoteTop = (controls.bomb.y-controls.bomb.radius*2.15f).coerceAtLeast(top+h*.08f)
                check(layout.bottom < remoteTop)
            }
            for ((n,b) in all.withIndex()) {
                check(b.left>=0 && b.right<=w && b.top>top && b.bottom<=layout.bottom && b.width>0 && b.height>0)
                check(b.contains(b.centerX,b.centerY))
                for (a in all.take(n)) check(b.right<=a.left || b.left>=a.right || b.bottom<=a.top || b.top>=a.bottom)
            }
            val pause = ArcadeHudLayout.pause(w,top)
            check(pause.card.left>=0 && pause.card.right<=w && pause.card.bottom<top)
            check(pause.card.contains(pause.leave.centerX,pause.leave.centerY))
            check(pause.card.contains(pause.resume.centerX,pause.resume.centerY))
            check(pause.leave.right<pause.resume.left)
        }
    }
    check(modern>=14 && fallback>0)
    check(ArcadeHudLayout.create(540f,960f,614f,false)!=null)
    check(ArcadeHudLayout.create(540f,960f,614f,true)!=null)
    check(ArcadeHudLayout.create(540f,0f,0f,false)==null)
    println("PASS: HUD and pause hit boxes avoid controls across 10 phone/tablet sizes, remote and compact fallback")
}
