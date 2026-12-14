package it.pryder.explodearena

/** Applies original indexed costume colors to freshly painted, higher-density RGB.
 *  Stock pixels select materials only; no original pixels or silhouettes are substituted.
 */
internal object PaintedCostume {
    private fun red(c: Int) = (c ushr 16) and 255
    private fun green(c: Int) = (c ushr 8) and 255
    private fun blue(c: Int) = c and 255
    private fun tone(c: Int) = (red(c)*54 + green(c)*183 + blue(c)*19 + 128) ushr 8

    // Select the red and teal dyes in the 3D renders. Warm skin, amber metal,
    // brown leather, eye whites and near-neutral shadows keep their own colors.
    fun cast(pixels: IntArray, palette: IntArray) {
        require(palette.size == 16)
        for (i in pixels.indices) {
            val c = pixels[i]
            if (c ushr 24 == 0) continue
            val r = red(c); val g = green(c); val b = blue(c)
            val scarlet = r > 22 && r > g*1.68f && r > b*1.45f && b >= g*.75f
            val teal = b > 16 && minOf(g,b) > r*1.28f && g > b*.60f
            if (!scarlet && !teal) continue
            val start = if (scarlet) 8 else 14
            val bands = if (scarlet) 2 else 5
            val value = if (scarlet) r else maxOf(g,b)
            val ramp = ((value-40f)/184f).coerceIn(0f,1f)*bands
            val step = minOf(bands-1,ramp.toInt())
            val low = palette[start-step]
            val high = palette[start-step-1]
            val blend = ramp-step
            val shade = minOf(1f,value/40f)
            val glint = maxOf(0,value-224)
            fun dye(a: Int, b: Int) = ((a+(b-a)*blend)*shade+glint).toInt().coerceIn(0,255)
            pixels[i] = (c and -0x1000000) or (dye(red(low),red(high)) shl 16) or
                (dye(green(low),green(high)) shl 8) or dye(blue(low),blue(high))
        }
    }

    fun apply(
        rgba: IntArray, indices: IntArray, frameW: Int, h: Int, frames: Int, scale: Int,
        base: IntArray, target: IntArray,
    ) {
        require(frameW > 0 && h > 0 && frames > 0 && scale in 2..8)
        val wide = frameW * frames
        val rasterWide = wide * scale
        require(indices.size == wide*h && rgba.size == rasterWide*h*scale)
        require(base.size == 16 && target.size == 16)
        if (base.contentEquals(target)) return

        val change = BooleanArray(16) { base[it] != target[it] }
        val colors = IntArray(16*256) { i ->
            val shade = i ushr 8
            val c = target[shade]
            val delta = ((((i and 255) - tone(base[shade])) * 3) / 4).coerceIn(-42,42)
            (red(c)+delta).coerceIn(0,255) shl 16 or
                ((green(c)+delta).coerceIn(0,255) shl 8) or
                (blue(c)+delta).coerceIn(0,255)
        }
        val materials = IntArray(indices.size) { i ->
            val argb = indices[i]
            if (argb ushr 24 >= 128) red(argb) and 15 else -1
        }
        // Interpolate between original logical sample centers within each
        // frame, avoiding square recolor edges or bleed from neighboring poses.
        val xL = IntArray(frameW*scale)
        val xR = IntArray(xL.size)
        val xf = IntArray(xL.size)
        for (x in xL.indices) {
            val center = x - scale/2
            val l = Math.floorDiv(center, scale)
            xL[x] = l.coerceIn(0,frameW-1)
            xR[x] = (l+1).coerceIn(0,frameW-1)
            xf[x] = Math.floorMod(center,scale)
        }
        for (y in 0 until h*scale) {
            val center = y - scale/2
            val top = Math.floorDiv(center,scale)
            val rowA = top.coerceIn(0,h-1) * wide
            val rowB = (top+1).coerceIn(0,h-1) * wide
            val fy = Math.floorMod(center,scale)
            for (f in 0 until frames) {
                val ox = f * frameW
                val dst = y*rasterWide + ox*scale
                for (x in xL.indices) {
                    val loc = dst+x
                    val src = rgba[loc]
                    if (src ushr 24 == 0) continue
                    val l = ox+xL[x]
                    val r = ox+xR[x]
                    val horizontal = xf[x]
                    val ir = scale-horizontal
                    val iy = scale-fy
                    val sampleTone = tone(src)
                    var ar=0; var ag=0; var ab=0; var weight=0; var painted=false
                    for (tap in 0..3) {
                        val slot = when (tap) {
                            0 -> rowA+l
                            1 -> rowA+r
                            2 -> rowB+l
                            else -> rowB+r
                        }
                        val w = when (tap) {
                            0 -> ir*iy
                            1 -> horizontal*iy
                            2 -> ir*fy
                            else -> horizontal*fy
                        }
                        val index = materials[slot]
                        if (index < 0 || w == 0) continue
                        val c = if (change[index]) {
                            painted = true
                            colors[(index shl 8) or sampleTone]
                        } else src
                        ar += red(c)*w; ag += green(c)*w; ab += blue(c)*w; weight += w
                    }
                    if (painted) rgba[loc] = (src and -0x1000000) or
                        (((ar+weight/2)/weight) shl 16) or (((ag+weight/2)/weight) shl 8) or
                        ((ab+weight/2)/weight)
                }
            }
        }
    }
}
