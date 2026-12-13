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
    check(m.rimAlpha(1,1,0) > 0 && m.rimAlpha(1,1,1) == 0)
    m.render(listOf(ArenaLightField.Light(40f,24f,56,76)),receiveFaces=true,blocked=wall)
    check(m.rimAlpha(1,1,0) == 0 && m.rimAlpha(1,1,1) > 0)
    m.render(emptyList(),receiveFaces=true,blocked=wall)
    check((0..3).all { m.rimAlpha(1,1,it) == 0 })
    println("PASS foundry highlights follow the illuminated face and clear with the source")
    m.render(source,receiveFaces=true,blocked=wall)
    val decay = (0..100).map { ArenaLightField.armPower(it / 100f) }
    check(decay.first() == 35 && decay.last() == 0 && decay[60] > 0)
    check(decay.zipWithNext().all { (a,b) -> a >= b && a-b <= 1 })
    val spark = ArenaLightField.Spark()
    for (seed in 0..255) for (i in 0..7) for (frame in 0..100) {
        spark.sample(i, seed, frame / 100f)
        check(kotlin.math.abs(spark.x) < 7f && kotlin.math.abs(spark.y) < 7f)
        check(spark.alpha in 0..224)
        if (frame == 0 || frame == 100) check(spark.alpha == 0)
    }
    println("PASS: 206848 spark samples stay within the center cell and fade to zero")
    val cast = ArenaLightField.Cast()
    m.projectCast(cast, source, 40f, 24f, true, wall)
    check(kotlin.math.abs(cast.x - 2.6f) < .001f)
    m.projectCast(cast, source, 24f, 24f, true, wall)
    check(cast.x > 4f)
    val right = ArenaLightField.Light(40f,24f,56,76)
    m.projectCast(cast, listOf(right), 24f, 24f, false) { _, _ -> false }
    check(cast.x < 0f)
    val pair = source + right
    m.projectCast(cast, pair, 24f, 24f, false) { _, _ -> false }
    val balanced = cast.x
    check(balanced in 0f..0.5f)
    m.projectCast(cast, pair.reversed(), 24f, 24f, false) { _, _ -> false }
    check(kotlin.math.abs(balanced - cast.x) < .001f)
    m.projectCast(cast, listOf(right), 40f, 24f, false) { _, _ -> false }
    check(cast.x.isFinite() && cast.y.isFinite())
    m.projectCast(cast, emptyList(), 40f, 24f, false) { _, _ -> false }
    check(kotlin.math.abs(cast.x - 2.6f) < .001f && cast.y == 1.5f)
    println("PASS: penumbra occlusion, solid faces, overlapping lights, center and reset")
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
    // Locked door blocks opposite receiver; opening it restores illumination.
    val gate = { x:Int,y:Int -> (x==1 && y==1) || y==1 && x!=1 }
    val north=listOf(ArenaLightField.Light(24f,8f,48,65))
    m.render(north,receiveFaces=true,blocked=gate)
    val closedH=m.gateGrades(24f,24f,true)
    check((closedH and 15)>0 && closedH ushr 4==0)
    val open = { x:Int,y:Int -> y==1 && x!=1 }
    m.render(north,receiveFaces=true,blocked=open)
    check(m.gateGrades(24f,24f,true) ushr 4>0)
    m.render(listOf(ArenaLightField.Light(8f,24f,48,65)),receiveFaces=true,blocked=wall)
    val closedV=m.gateGrades(24f,24f,false)
    check((closedV and 15)>0 && closedV ushr 4==0)
    val west = m.steelGrades(1,1)
    check((west and 0x0f0f) != 0 && (west and 0xf0f0) == 0)
    val eastSource = listOf(ArenaLightField.Light(40f,24f,48,65))
    m.render(eastSource,receiveFaces=true,blocked=wall)
    val east = m.steelGrades(1,1)
    check((east and 0xf0f0) != 0 && (east and 0x0f0f) == 0)
    m.render(source,receiveFaces=true,blocked={x,y -> (x==1 || x==2) && y==1})
    check(m.steelGrades(2,1) == 0)
    m.render(emptyList(),receiveFaces=true,blocked=gate)
    check(m.gateGrades(24f,24f,true)==0 && m.propGrade(18f,18f)==0)
    check(m.steelGrades(1,1)==0)
    m.render(listOf(ArenaLightField.Light(8f,24f,48,73)),receiveFaces=true){_,_->false}
    val actor = m.actorBands(28f,24f)
    check((actor and 15) > ((actor ushr 8) and 15))
    m.render(listOf(ArenaLightField.Light(8f,24f,48,73)),receiveFaces=true,blocked=wall)
    check((m.actorBands(40f,24f) and 0xfff) == 0)
    m.render(emptyList(),receiveFaces=true){_,_->false}
    check(m.actorBands(28f,24f)==0)
    println("PASS actor diffuse gradient: facing side, wall occlusion and unlit fallback")
    println("PASS directional steel receivers: near face, wall occlusion and unlit fallback")
    println("PASS warm prop receiver grades, near/far gate faces, open passage and unlit fallback")
    println("PASS 2D light falloff, occlusion, corner blocking, max intensity and complete cleanup")
}
