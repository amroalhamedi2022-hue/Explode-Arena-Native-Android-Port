package it.pryder.explodearena

internal fun checkArenaLights() {
    val m=ArenaLightField(80,80)
    fun pixel(x:Int,y:Int)=m.pixels[(y/4)*m.width+x/4] ushr 24
    val source=listOf(ArenaLightField.Light(8f,24f,56,76))
    m.render(source){_,_->false}
    check(pixel(8,24)>pixel(24,24))
    check(pixel(24,24)>pixel(40,24) && pixel(40,24)>0)
    m.render(source){x,y -> x==1 && y==1}
    check(pixel(8,24)>0 && pixel(24,24)==0 && pixel(40,24)==0)
    check(pixel(8,8)>0)
    val wall = { x:Int,y:Int -> x==1 && y==1 }
    m.render(source,receiveFaces=true,blocked=wall)
    check(pixel(16,24)>pixel(24,24) && pixel(24,24)==0 && pixel(40,24)==0)
    check(m.energyAt(18f,24f)==pixel(16,24))
    val shadow=IntArray(m.pixels.size)
    fun shade(x:Int,y:Int)=shadow[(y/4)*m.width+x/4] ushr 24
    m.shadows(shadow,wall)
    check(shade(24,24)==0 && shade(32,24)>shade(36,24) && shade(44,24)==0)
    m.shadows(shadow){_,_->false}
    check(shadow.all{it==0})
    check(!m.visible(8f,8f,30f,30f){x,y -> x==1&&y==0})
    check(m.visible(30f,30f,8f,8f){_,_->false})
    check(m.visible(8f,8f,8f,70f){_,_->false})
    check(m.visible(8f,8f,70f,8f){_,_->false})
    m.render(List(20){source[0]}){_,_->false}
    check(m.pixels.maxOf{it ushr 24}<=76)
    m.render(emptyList()){_,_->false}
    check(m.pixels.all{it==0})
    println("PASS 2D light falloff, occlusion, corner blocking, max intensity and complete cleanup")
}
