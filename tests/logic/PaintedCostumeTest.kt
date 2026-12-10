package it.pryder.explodearena

internal fun checkPaintedCostumes() {
    fun rgba(r:Int,g:Int,b:Int,a:Int=255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    fun idx(i:Int) = rgba(i,0,0)
    val base = IntArray(16)
    base[2] = rgba(173,145,99)
    base[7] = rgba(180,0,0)
    base[11] = rgba(0,140,160)
    for (i in 1..8) {
        val target = base.copyOf().also { it[7]=rgba(1,70+i*6,170+i*8); it[11]=rgba(140+i*8,100,10) }
        val markers = intArrayOf(idx(7),idx(2), idx(11),0)
        val src = IntArray(16) { rgba(155,8,13,140+it) }
        src[0] = 0
        val expectedAlpha = src.map { it ushr 24 }
        // 2 frames, 2x1 logical pixels per frame, 2× paint.
        PaintedCostume.apply(src,markers,2,1,2,2,base,target)
        check(src.map { it ushr 24 }==expectedAlpha && src[0]==0)
        check((src[1] and 255) > 150)
        check(src[3]==rgba(155,8,13,143)) // exact neutral at logical center
        check(((src[5] ushr 16) and 255) > (src[5] and 255)) // other pose, no cross-frame bleed
        check(src[1]!=(src[2])) // sub-pixel transition
    }
    val untouched = IntArray(16) { rgba(7+it,3,4,180) }
    val expected = untouched.copyOf()
    PaintedCostume.apply(untouched,intArrayOf(idx(7),idx(2),idx(11),0),2,1,2,2,base,base.copyOf())
    check(untouched.contentEquals(expected))
    // Exercise the actual shipped palette table, not only the synthetic
    // cross-frame case above. At exact centers each original color is used.
    val paletteJson = java.io.File("app/src/main/assets/anim/player_palettes.json").readText()
    val palettes = Regex("#[0-9A-Fa-f]{6}").findAll(paletteJson)
        .map { it.value.substring(1).toInt(16) or -0x1000000 }.toList().chunked(16)
    check(palettes.size == 9 && palettes.all { it.size==16 })
    for (p in palettes) {
        val nativeBase = palettes.first().toIntArray()
        val target = p.toIntArray()
        val markers = IntArray(16,::idx)
        val raster = IntArray(16*8*8) { j -> nativeBase[(j%128)/8] }
        PaintedCostume.apply(raster,markers,16,1,1,8,nativeBase,target)
        for (k in 0..15) check(raster[4*128+k*8+4]==target[k])
    }
    println("PASS painted costume preserves alpha and neutrals, interpolates material, and never crosses pose boundaries")
}
