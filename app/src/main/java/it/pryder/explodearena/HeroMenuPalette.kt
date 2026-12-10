package it.pryder.explodearena

/** Apply the original two clothing ramps to authored fabric, never to neutral or skin colors. */
internal object HeroMenuPalette {
    private fun channel(value: Int, bits: Int) = (value ushr bits) and 255

    private fun ramp(pal: IntArray, first: Int, last: Int, value: Int): Int {
        val position = ((255 - value).coerceIn(0,255) * (last-first) * 256 + 127) / 255
        val low = (first + (position ushr 8)).coerceAtMost(last)
        val high = (low + 1).coerceAtMost(last)
        val fraction = position and 255
        val a = pal[low]; val b = pal[high]
        fun mix(bits: Int) = (channel(a,bits)*(256-fraction)+channel(b,bits)*fraction+128) ushr 8
        return (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    fun tint(pixel: Int, palette: IntArray): Int {
        val alpha = channel(pixel,24)
        if (alpha==0 || palette.size<16) return pixel
        val r=channel(pixel,16); val g=channel(pixel,8); val b=channel(pixel,0)
        // Edge pixels mix into another material rather than turning its boundary into a hard line.
        val red = ((r-maxOf(g,b)*2)*6).coerceIn(0,255)
        val cyan = ((minOf(g,b)-r*2)*6).coerceIn(0,255)
        if (red==0 && cyan==0) return pixel
        val target = if (red>=cyan) ramp(palette,6,8,r) else ramp(palette,9,14,maxOf(g,b))
        val weight = maxOf(red,cyan)
        fun blend(old: Int,bits: Int)=(old*(255-weight)+channel(target,bits)*weight+127)/255
        return (alpha shl 24) or (blend(r,16) shl 16) or (blend(g,8) shl 8) or blend(b,0)
    }
}
