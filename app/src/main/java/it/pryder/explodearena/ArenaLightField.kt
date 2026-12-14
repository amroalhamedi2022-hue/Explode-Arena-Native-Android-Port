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

        fun armPower(age: Float): Int {
            val remaining = 1f - age.coerceIn(0f, 1f)
            return (35f * remaining * remaining + .5f).toInt()
        }
    }
    /** Closed-form particle paths, evaluated at animation time, without RNG or a simulation tick. */
    class Spark {
        var x = 0f
        var y = 0f
        var alpha = 0
        fun sample(index: Int, seed: Int, age: Float) {
            val code = (seed xor (index * 173)) and 255
            val t = ((age - (code and 3)*.024f) * (1.11f + (code ushr 6)*.12f)).coerceIn(0f, 1f)
            val vx = (if ((index and 1) == 0) -1f else 1f) * (3.4f + (code and 15)*.22f)
            x = vx*t*(2f-t)
            y = t*(10f*t - 11f - ((code ushr 3) and 7)*.65f)
            alpha = (224f * min(1f, t*9f) * (1f-t)*(1f-t)).toInt()
        }
    }

    data class Light(val x: Float, val y: Float, val radius: Int, val opacity: Int)
    /** Reused by the renderer. Combine visible emitters before displacing the
     * penumbra. The fixed contact core is never translated by this vector. */
    class Cast {
        var x = 2.6f
        var y = 1.5f
    }

    fun projectCast(out: Cast, lights: List<Light>, x: Float, y: Float,
                    solid: Boolean, blocked: (Int, Int) -> Boolean) {
        var dx = 0f
        var dy = 0f
        var total = 0f
        for (i in 0 until min(MAX_LIGHTS, lights.size)) {
            val light = lights[i]
            val vx = x - light.x
            val vy = y - light.y
            val d2 = vx*vx + vy*vy
            val radius = light.radius.coerceIn(1, 64)
            if (d2 >= radius*radius) continue
            val q = 1f - d2/(radius*radius)
            val power = q*q*light.opacity.coerceIn(0, 76)
            if (power == 0f || !trace(light.x, light.y, x, y, solid, blocked)) continue
            // Soften the singularity directly beneath a light.
            val weight = power / kotlin.math.sqrt(d2 + 9f)
            dx += vx * weight
            dy += vy * weight
            total += power
        }
        val inv = 1f/(18f + total)
        out.x = (2.6f*18f + dx*5.5f)*inv
        out.y = (1.5f*18f + dy*5.5f)*inv
    }

    val width = (worldW + SAMPLE - 1) / SAMPLE
    val height = (worldH + SAMPLE - 1) / SAMPLE
    val pixels = IntArray(width * height)
    private val strength = IntArray(width * height)

    fun energyAt(x: Float, y: Float): Int =
        strength[(y.toInt()/SAMPLE).coerceIn(0,height-1)*width +
            (x.toInt()/SAMPLE).coerceIn(0,width-1)]

    /** Sample the four bevels just inside a solid cell. A blocked face
     * receives no reflection, even if the opposite face is fully illuminated. */
    fun rimAlpha(cx: Int, cy: Int, edge: Int): Int {
        val u = when (edge) { 0 -> 2f; 1 -> 14f; else -> 8f }
        val v = when (edge) { 2 -> 2f; 3 -> 14f; else -> 8f }
        val energy = energyAt(cx * 16f + u, cy * 16f + v)
        return (energy * energy / 9).coerceAtMost(100)
    }

    /** Restrained receiver response from the same occluded field as the sand. */
    fun propGrade(x: Float, y: Float): Int = (energyAt(x, y) / 5).coerceIn(0, 8)

    /** Stronger of the local horizontal/vertical gradients. Three matte
     * bands plus one axis bit, sampled from the existing occluded field. */
    fun actorBands(x: Float, y: Float): Int {
        fun grade(px: Float, py: Float) = ((energyAt(px, py) - 2) / 7).coerceIn(0, 8)
        val center = grade(x, y)
        val west = grade(x-4f, y)
        val east = grade(x+4f, y)
        val north = grade(x, y-4f)
        val south = grade(x, y+4f)
        val vertical = abs(north-south) > abs(west-east)
        val near = if (vertical) north else west
        val far = if (vertical) south else east
        return near or (center shl 4) or (far shl 8) or (if (vertical) 0x1000 else 0)
    }

    /** Four receiver quadrants packed as 4-bit grades. Samples stay inside
     * the tile, so its blocked far face does not inherit the near-face glint. */
    fun steelGrades(cx: Int, cy: Int): Int {
        var result = 0
        for (q in 0..3) {
            val x = cx * CELL + if (q and 1 == 0) 2f else 14f
            val y = cy * CELL + if (q and 2 == 0) 2f else 14f
            val grade = ((energyAt(x, y) - 5) / 4).coerceIn(0, 8)
            result = result or (grade shl (4 * q))
        }
        return result
    }

    /** Low nibble: north/west face; high nibble: south/east face. */
    fun gateGrades(x: Float, y: Float, horizontal: Boolean): Int {
        val dx = if (horizontal) 0f else 6f
        val dy = if (horizontal) 6f else 0f
        return propGrade(x-dx, y-dy) or (propGrade(x+dx, y+dy) shl 4)
    }

    /** One shared directional penumbra and contact edge, receiving on walkable sand only. */
    fun shadows(out: IntArray, blocked: (Int, Int) -> Boolean) {
        require(out.size == pixels.size)
        for (py in 0 until height) for (px in 0 until width) {
            val x = px*SAMPLE+SAMPLE/2
            val y = py*SAMPLE+SAMPLE/2
            fun at(dx: Int, dy: Int) =
                blocked(Math.floorDiv(x+dx,CELL),Math.floorDiv(y+dy,CELL))
            var opacity = 0
            if (!at(0,0)) {
                if (at(-8,-5)) opacity += 21
                if (at(-6,-3)) opacity += 20
                if (at(-4,-2)) opacity += 21
                if (at(2,0) || at(0,2) || at(-2,0) || at(0,-2)) opacity += 20
            }
            out[py*width+px] = if(opacity==0) 0 else (opacity shl 24) or 0x00271b15
        }
    }

    fun render(lights: List<Light>, receiveFaces: Boolean = false, blocked: (Int, Int) -> Boolean) {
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
                val cx=floor(x/CELL).toInt(); val cy=floor(y/CELL).toInt()
                val surface=blocked(cx,cy)
                if (surface && !receiveFaces) continue
                val response = if (!surface) 1f else {
                    // Only the near face receives warm light; the rest of this cell
                    // still occludes anything behind it.
                    val u=x-cx*CELL; val v=y-cy*CELL
                    val sx=floor(light.x/CELL).toInt(); val sy=floor(light.y/CELL).toInt()
                    val a=if(sx<cx) u else if(sx>cx) CELL-u else CELL.toFloat()
                    val b=if(sy<cy) v else if(sy>cy) CELL-v else CELL.toFloat()
                    (.68f-min(a,b)*.085f).coerceAtLeast(0f)
                }
                val value=(opacity*q*q*response).toInt()
                val p=py*width+px
                if (value<=strength[p] || !trace(light.x, light.y, x, y, surface, blocked)) continue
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
                         blocked: (Int, Int) -> Boolean): Boolean = trace(sx,sy,dx,dy,false,blocked)

    private fun trace(sx: Float, sy: Float, dx: Float, dy: Float, receiveFace: Boolean,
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
            if(blocked(x,y) && !(receiveFace && x==ex && y==ey)) return false
        }
        return true
    }
}

/** Bounded visual history. Marks never participate in collision, danger or drop checks. */
internal class BlastResidue {
    class Mark {
        var x = 0f
        var y = 0f
        var age = LIFE
        var seed = 0
    }
    companion object {
        const val LIFE = 3.2f
        const val LIMIT = 16
    }
    val marks = Array(LIMIT) { Mark() }
    private var cursor = 0
    fun ignite(cx: Int, cy: Int) {
        val x = cx*16f+8f
        val y = cy*16f+8f
        val mark = marks.firstOrNull { it.age < LIFE && it.x == x && it.y == y }
            ?: marks[cursor].also { cursor=(cursor+1)%LIMIT }
        mark.x=x; mark.y=y; mark.age=0f
        mark.seed = ((cx*131) xor (cy*197)) and 255
    }
    fun advance(dt: Float) {
        for (m in marks) if (m.age < LIFE) m.age += dt
    }
}
