package it.pryder.explodearena

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Low-resolution world-space light. Every visible sample casts a 2-D ray through the real arena grid. */
internal class ArenaLightField(worldW: Int, worldH: Int) {
    companion object {
        const val SAMPLE = 4
        const val CELL = 16
        const val MAX_LIGHTS = 6
    }
    data class Light(val x: Float, val y: Float, val radius: Int, val opacity: Int)
    val width = (worldW + SAMPLE - 1) / SAMPLE
    val height = (worldH + SAMPLE - 1) / SAMPLE
    val pixels = IntArray(width * height)
    private val strength = IntArray(width * height)

    fun render(lights: List<Light>, blocked: (Int, Int) -> Boolean) {
        strength.fill(0)
        for (i in 0 until min(MAX_LIGHTS,lights.size)) {
            val light = lights[i]
            val radius = light.radius.coerceIn(1,64)
            val opacity = light.opacity.coerceIn(0,76)
            val l = max(0,floor((light.x-radius)/SAMPLE).toInt())
            val r = min(width-1,ceil((light.x+radius)/SAMPLE).toInt())
            val t = max(0,floor((light.y-radius)/SAMPLE).toInt())
            val b = min(height-1,ceil((light.y+radius)/SAMPLE).toInt())
            val square = radius*radius
            for (py in t..b) for (px in l..r) {
                val x = px*SAMPLE+SAMPLE*.5f
                val y = py*SAMPLE+SAMPLE*.5f
                val dx = x-light.x; val dy = y-light.y
                val q = 1f-(dx*dx+dy*dy)/square
                if (q <= 0f) continue
                val value=(opacity*q*q).toInt()
                val p=py*width+px
                if (value<=strength[p] || !visible(light.x, light.y, x, y, blocked)) continue
                strength[p]=value
            }
        }
        for (i in pixels.indices) {
            val alpha=strength[i]
            pixels[i]=if(alpha==0) 0 else (alpha shl 24) or 0x00e09d55
        }
    }

    /** Grid DDA with conservative corner crossing to prevent light leaks between touching walls. */
    internal fun visible(sx: Float, sy: Float, dx: Float, dy: Float,
                         blocked: (Int, Int) -> Boolean): Boolean {
        var x=floor(sx/CELL).toInt(); var y=floor(sy/CELL).toInt()
        val ex=floor(dx/CELL).toInt(); val ey=floor(dy/CELL).toInt()
        if (blocked(x,y)) return false
        val vx=dx-sx; val vy=dy-sy
        val stepX=if(vx<0) -1 else 1
        val stepY=if(vy<0) -1 else 1
        val stepTX=if(vx==0f) Float.POSITIVE_INFINITY else CELL/abs(vx)
        val stepTY=if(vy==0f) Float.POSITIVE_INFINITY else CELL/abs(vy)
        var tx=if(vx==0f) Float.POSITIVE_INFINITY else ((x+if(stepX>0) 1 else 0)*CELL-sx)/vx
        var ty=if(vy==0f) Float.POSITIVE_INFINITY else ((y+if(stepY>0) 1 else 0)*CELL-sy)/vy
        while (x!=ex || y!=ey) {
            if (x==ex) { y+=stepY;ty+=stepTY }
            else if (y==ey) { x+=stepX;tx+=stepTX }
            else if (abs(tx-ty)<=.00001f) {
                if (blocked(x+stepX,y)||blocked(x,y+stepY)) return false
                x+=stepX;y+=stepY;tx+=stepTX;ty+=stepTY
            } else if (tx<ty) { x+=stepX;tx+=stepTX }
            else { y+=stepY;ty+=stepTY }
            if(blocked(x,y)) return false
        }
        return true
    }
}
