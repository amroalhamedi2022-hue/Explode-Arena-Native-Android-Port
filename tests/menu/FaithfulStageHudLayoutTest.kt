package it.pryder.explodearena

internal fun testFaithfulStageHudLayout() {
    for ((w,h) in listOf(320f to 640f,360f to 800f,540f to 960f,800f to 1280f,1600f to 2560f)) {
        val top=(h*.64f).toInt().toFloat()
        val m=checkNotNull(FaithfulStageHudLayout.create(w,h,top))
        val c=TouchControls.forSurface(w,h,top)
        val boxes=listOf(m.lives,m.keys,m.score,m.life,m.gear,m.menu)
        check(m.bar.top==top && m.bar.bottom<c.stick.y-c.stick.radius)
        check(boxes.all { it.left>=0 && it.right<=w && it.top>=top && it.bottom<h })
        for ((i,x) in boxes.withIndex()) for (y in boxes.drop(i+1))
            check(x.right<=y.left || y.right<=x.left || x.bottom<=y.top || y.bottom<=x.top)
        check(m.menu == HudBox(w*.78f,top+h*.015f,w*.97f,top+h*.065f))
        check(!m.menu.contains(c.bomb.x,c.bomb.y))
    }
    check(FaithfulStageHudLayout.create(0f,0f,0f)==null)
    println("PASS Stage 1 blue HUD: both original rows, exact Menu hitbox and separated controls at five sizes")
}
