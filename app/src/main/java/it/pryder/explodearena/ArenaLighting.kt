package it.pryder.explodearena

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** Draw-only pass; this never feeds light or shadow into collision, movement or AI. */
internal class ArenaLighting(
    private val level: Level,
    private val steelWorks: Boolean = false,
    private val directionalActors: Boolean = false,
    private val foundry: Boolean = false,
) {
    private val field = ArenaLightField(level.width,level.height)
    private val bitmap = Bitmap.createBitmap(field.width,field.height,Bitmap.Config.ARGB_8888)
    private val ambient = Bitmap.createBitmap(field.width,field.height,Bitmap.Config.ARGB_8888)
    private val ambientPixels = IntArray(field.width*field.height)
    private val occluders = BooleanArray(level.gridW*level.gridH)
    private val nextOccluders = BooleanArray(occluders.size)
    // Permanent wall shadows are separate from prop footprints. The collision
    // grid is still the exact same blocker input for the existing fire lights.
    private val fixedWalls = BooleanArray(level.gridW * level.gridH) { level.grid[it] == Level.WALL }
    private fun wallAt(x: Int, y: Int): Boolean =
        x !in 0 until level.gridW || y !in 0 until level.gridH || fixedWalls[y * level.gridW + x]
    private val groundReceiver = Path().apply {
        for (y in 0 until level.gridH) {
            var x = 0
            while (x < level.gridW) {
                if (wallAt(x, y)) { x++; continue }
                val start = x
                while (x < level.gridW && !wallAt(x, y)) x++
                addRect(start*16f, y*16f, x*16f, (y+1)*16f, Path.Direction.CW)
            }
        }
    }
    private val liveContactReceiver = Path()
    private fun updateLiveContactReceiver() {
        liveContactReceiver.rewind()
        for (y in 0 until level.gridH) {
            var x = 0
            while (x < level.gridW) {
                if (blocked(x, y)) { x++; continue }
                val start = x
                while (x < level.gridW && !blocked(x, y)) x++
                liveContactReceiver.addRect(start*16f, y*16f, x*16f, (y+1)*16f, Path.Direction.CW)
            }
        }
    }

    private val filtered = Paint(Paint.FILTER_BITMAP_FLAG)
    private val litPaint = Paint()
    private val materialGrades = Array(9) { step ->
        LightingColorFilter(Color.WHITE,Color.rgb(step*3,step*2,step))
    }
    private val steelGrades = Array(9) { step ->
        LightingColorFilter(Color.WHITE, Color.rgb(step * 4, step * 3, step * 2))
    }
    private var ambientValid = false
    private var lastStep = -1L
    private val bounds = RectF(0f,0f,field.width*ArenaLightField.SAMPLE.toFloat(),
        field.height*ArenaLightField.SAMPLE.toFloat())
    private val lights = ArrayList<ArenaLightField.Light>(ArenaLightField.MAX_LIGHTS)
    private val renderedLights = ArrayList<ArenaLightField.Light>(ArenaLightField.MAX_LIGHTS)
    private var previousFlames = 0
    private var previousBombs = 0
    private val lightPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f,0f,1f,intArrayOf(Color.argb(166,25,16,10),
            Color.argb(82,34,22,15),Color.TRANSPARENT),floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
    }
    private val cast = ArenaLightField.Cast()
    private val blocker: (Int, Int) -> Boolean = ::blocked
    private var drawTick = -1

    private fun blocked(x: Int, y: Int): Boolean =
        x !in 0 until level.gridW || y !in 0 until level.gridH || occluders[y*level.gridW+x]

    fun ground(c: Canvas, g: Game) {
        // Reuse occlusion and light fields across interpolated display frames.
        if (lastStep == g.simulationStep) {
            c.drawBitmap(ambient,null,bounds,filtered)
            if ((foundry || steelWorks) && lights.isNotEmpty()) drawReflections(c)
            return
        }
        lastStep = g.simulationStep
        for (i in nextOccluders.indices) nextOccluders[i] = level.grid[i]!=Level.FREE
        for (door in g.doors) if (!door.open && door.cx in 0 until level.gridW && door.cy in 0 until level.gridH)
            nextOccluders[door.cy*level.gridW+door.cx]=true
        val changed = !ambientValid || !occluders.contentEquals(nextOccluders)
        if (changed) {
            nextOccluders.copyInto(occluders)
            updateLiveContactReceiver()
        }
        if (!ambientValid) {
            field.shadows(ambientPixels,::wallAt)
            ambient.setPixels(ambientPixels,0,field.width,0,0,field.width,field.height)
            ambientValid=true
        }
        c.drawBitmap(ambient,null,bounds,filtered)
        // End-of-round simulation freezes the match clock while flame ages still advance.
        val tick=if (g.flames.isEmpty()) (g.time*16f).toInt() else (g.flames[0].t*32f).toInt()
        if (drawTick != tick || changed || g.flames.size != previousFlames || g.bombs.size != previousBombs) {
            previousFlames = g.flames.size
            previousBombs = g.bombs.size
            lights.clear()
            for (flame in g.flames) {
                if (flame.kind!="flame_center") continue
                val p=(1f-flame.t/Game.FLAME_TIME).coerceIn(0f,1f)
                if (p > .07f) {
                    val flash = ((p-.82f)/.18f).coerceIn(0f,1f)
                    val reach = 37 + (12*p+11*flash).toInt()
                    lights.add(ArenaLightField.Light(flame.cx*16+8f,flame.cy*16+8f,reach,(76*p).toInt()))
                }
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
            }
            // Reserve reach in all directions before filling the connectors.
            // Otherwise one long arm can consume the remaining light budget.
            for (pass in 0..1) {
                if (lights.size == ArenaLightField.MAX_LIGHTS) break
                for (flame in g.flames) {
                    if (flame.kind == "flame_center") continue
                    val connector = flame.kind == "flame_v" || flame.kind == "flame_h"
                    if (connector != (pass == 1)) continue
                    val power = ArenaLightField.armPower(flame.t / Game.FLAME_TIME)
                    if (power == 0) continue
                    lights.add(ArenaLightField.Light(flame.cx*16+8f, flame.cy*16+8f, 26, power))
                    if (lights.size == ArenaLightField.MAX_LIGHTS) break
                }
            }
            for (bomb in g.bombs) {
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
                if(!bomb.remote) lights.add(ArenaLightField.Light(bomb.x,bomb.y,29,40))
            }
            // Reuse the field for stationary emitters. Invalidate on every
            // occluder change, including doors moving while no lights exist.
            if (changed || renderedLights != lights) {
                renderedLights.clear()
                for (i in lights.indices) renderedLights.add(lights[i])
                if (lights.isNotEmpty()) {
                    field.render(lights, receiveFaces = true, blocked = blocker)
                    bitmap.setPixels(field.pixels,0,field.width,0,0,field.width,field.height)
                }
            }
            drawTick=tick
        }
        if ((foundry || steelWorks) && lights.isNotEmpty()) drawReflections(c)
    }

    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 205, 136)
        strokeCap = Paint.Cap.ROUND
        strokeWidth = .65f
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }

    // Draw only on the exposed milled edges, behind live objects. The light
    // field already accounts for solid tiles, breakables and moving gates.
    private fun drawReflections(c: Canvas) {
        for (i in fixedWalls.indices) {
            if (!fixedWalls[i]) continue
            val cx = i % level.gridW
            val cy = i / level.gridW
            val x = cx * 16f
            val y = cy * 16f
            for (edge in 0..3) {
                val alpha = field.rimAlpha(cx, cy, edge)
                if (alpha == 0) continue
                rim.alpha = alpha
                when (edge) {
                    0 -> if (!wallAt(cx-1, cy)) c.drawLine(x+.7f, y+1, x+.7f, y+11, rim)
                    1 -> if (!wallAt(cx+1, cy)) c.drawLine(x+15.3f, y+1, x+15.3f, y+11, rim)
                    2 -> if (!wallAt(cx, cy-1)) c.drawLine(x+1, y+.6f, x+15, y+.6f, rim)
                    3 -> if (!wallAt(cx, cy+1)) c.drawLine(x+1, y+11.5f, x+15, y+11.5f, rim)
                }
            }
        }
    }

    fun structureContact(c: Canvas, g: Game, x0: Int, y0: Int, x1: Int, y1: Int) {
        // Draw onto sand before live props and light, never over nearby walls.
        c.save()
        c.clipPath(groundReceiver)
        for (cy in y0 until y1) for (cx in x0 until x1) {
            if (!g.brickVisibleAt(cx, cy)) continue
            if (steelWorks && level.isSteelBrick(cx, cy)) contact(c, cx*16f+9.5f, cy*16f+13.1f, 6.9f, 3.05f, actorsReact, solid = true)
            else if (level.meadowGrassContact(cx, cy)) contact(c, cx*16f+8f, cy*16f+13.6f, 5.7f, 2.25f, actorsReact, solid = true)
            else contact(c, cx*16f+8.75f, cy*16f+11.6f, 6.5f, 3.7f, actorsReact, solid = true)
        }
        for (door in g.doors) {
            val x = door.cx*16f+8f
            val y = door.cy*16f+8f
            // Posts stay put even when the leaf lifts. No rectangular shadow
            // sticks across the opening or remains after a brick is removed.
            if (door.horizontal) {
                contact(c,x-9.3f,y+5.25f,3f,2.25f)
                contact(c,x+9.3f,y+5.25f,3f,2.25f)
                if (!door.open) contact(c,x,y+4.6f,6.8f,2.25f)
            } else {
                contact(c,x-3.85f,y-8f,2.55f,2.2f)
                contact(c,x-3.85f,y+9f,2.55f,2.2f)
                if (!door.open) contact(c,x-3.7f,y+1.7f,2.7f,6.3f)
            }
        }
        c.restore()
    }

    /** Stage 12's registered dynamic cells are steel, never the matte floor.
     * Clip the original alpha-bearing artwork itself; no extra bright quad
     * can leak onto nearby walls, props, the HUD or a destroyed brick. */
    val respondsToSteel: Boolean get() = steelWorks && lights.isNotEmpty()

    fun drawBrick(c: Canvas, cx: Int, cy: Int, p: Paint, draw: (Paint) -> Unit) {
        val grades = if (respondsToSteel && level.isSteelBrick(cx, cy)) field.steelGrades(cx, cy) else 0
        if (grades == 0) { draw(p); return }
        for (q in 0..3) {
            val grade = (grades ushr (4 * q)) and 15
            val x = cx * 16f + (q and 1) * 8f
            val y = cy * 16f + (q ushr 1) * 8f
            val save = c.save()
            c.clipRect(x, y, x+8f, y+8f)
            if (grade == 0) draw(p)
            else {
                litPaint.set(p)
                litPaint.colorFilter = steelGrades[grade]
                draw(litPaint)
            }
            c.restoreToCount(save)
        }
    }

    private val spark = ArenaLightField.Spark()
    private val ember = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val haze = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, Color.rgb(86, 74, 62), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    /** Small, local accents, after fire and before actors. No extra bitmap or offscreen layer. */
    fun embers(c: Canvas, flames: List<Flame>, offset: Float) {
        var remaining = 6
        for (i in flames.indices) {
            val f = flames[i]
            if (f.kind != "flame_center") continue
            val x = f.cx*16f + 8f
            val y = f.cy*16f + 8f
            if (c.quickReject(x-8f, y-8f, x+8f, y+8f, Canvas.EdgeType.AA)) continue
            val age = ((f.t+offset) / Game.FLAME_TIME).coerceIn(0f, 1f)
            val seed = (f.cx*73) xor (f.cy*151)
            val restore = c.save()
            c.clipRect(x-8f, y-8f, x+8f, y+8f)
            if (age > .42f) {
                val t = (age-.42f)/.58f
                haze.alpha = (184f*t*(1f-t)).toInt().coerceIn(0, 46)
                c.save()
                c.translate(x + 1.3f*t, y - 3.6f*t)
                c.scale(3f + t*3f, 2f + t*2f)
                c.drawCircle(0f, 0f, 1f, haze)
                c.restore()
            }
            for (j in 0..7) {
                spark.sample(j, seed, age)
                if (spark.alpha == 0) continue
                ember.color = if (j % 3 == 0) Color.rgb(255,237,155) else Color.rgb(255,162,54)
                ember.alpha = spark.alpha
                ember.strokeWidth = .18f + .24f*(1f-age)
                c.drawLine(x + spark.x*.9f, y + spark.y*.9f, x + spark.x, y + spark.y, ember)
            }
            c.restoreToCount(restore)
            if (--remaining == 0) break
        }
    }

    fun illuminate(c: Canvas) {
        if(lights.isNotEmpty()) {
            // Sand and visible stone faces receive the same field. Flame art and
            // the HUD are not color-graded by this pass.
            c.save()
            c.clipRect(0f,0f,level.width.toFloat(),level.height.toFloat())
            c.drawBitmap(bitmap,null,bounds,lightPaint)
            c.restore()
        }
    }

    fun material(p: Paint, x: Float, y: Float): Paint {
        if (lights.isEmpty()) return p
        val step = (field.energyAt(x,y)/8).coerceIn(0,materialGrades.lastIndex)
        if (step == 0) return p
        litPaint.set(p)
        litPaint.colorFilter = materialGrades[step]
        return litPaint
    }

    private val actorsReact: Boolean get() = directionalActors && lights.isNotEmpty()

    /**
     * Keep the same frame, sprite alpha, anchor and depth ordering. The bands
     * reflect only the local gradient, not a full-sprite specular white wash.
     */
    fun drawActor(c: Canvas, a: Anim, frame: Int, sx: Float, sy: Float,
                  wx: Float, wy: Float, p: Paint) {
        if (lights.isEmpty()) { a.draw(c,frame,sx,sy,p); return }
        if (!actorsReact) { a.draw(c, frame, sx, sy, material(p, wx, wy)); return }
        val bands = field.actorBands(wx, wy)
        val first = bands and 15
        val middle = (bands ushr 4) and 15
        val last = (bands ushr 8) and 15
        fun draw(grade: Int) {
            if (grade == 0) a.draw(c, frame, sx, sy, p)
            else {
                litPaint.set(p)
                litPaint.colorFilter = materialGrades[grade]
                a.draw(c, frame, sx, sy, litPaint)
            }
        }
        if (first == middle && middle == last) { draw(middle); return }
        val vertical = (bands and 0x1000) != 0
        val x = a.origin(sx,a.ax)
        val y = a.origin(sy,a.ay)
        val end = if (vertical) a.h else a.w
        for (band in 0..2) {
            val from = (end * band / 3).toFloat()
            val to = (end * (band + 1) / 3).toFloat()
            val save = c.save()
            if (vertical) c.clipRect(x, y+from, x+a.w, y+to)
            else c.clipRect(x+from, y, x+to, y+a.h)
            draw((bands ushr (band * 4)) and 15)
            c.restoreToCount(save)
        }
    }

    private fun propPaint(p: Paint, grade: Int): Paint {
        if (grade == 0) return p
        litPaint.set(p)
        litPaint.colorFilter = materialGrades[grade]
        return litPaint
    }

    fun propMaterial(p: Paint, x: Float, y: Float): Paint =
        if (lights.isEmpty()) p else propPaint(p, field.propGrade(x, y))

    /** Keep the shadow side of a closed gate from receiving its bright face's grade. */
    fun drawGate(c: Canvas, a: Anim, frame: Int, x: Float, y: Float, horizontal: Boolean, p: Paint) {
        if (lights.isEmpty()) {
            a.draw(c,frame,x,y,p)
            return
        }
        val grades = field.gateGrades(x,y,horizontal)
        val first = grades and 15
        val second = grades ushr 4
        if (first == second) {
            a.draw(c,frame,x,y,propPaint(p,first))
            return
        }
        val left = (x-a.ax).toInt().toFloat()
        val top = (y-a.ay).toInt().toFloat()
        val right = left+a.w
        val bottom = top+a.h
        // Identical pivot and frame on both sides. Complementary clips partition
        // the original sprite; they neither add a plate nor change silhouettes.
        c.save()
        if (horizontal) c.clipRect(left,top,right,y) else c.clipRect(left,top,x,bottom)
        a.draw(c,frame,x,y,propPaint(p,first))
        c.restore()
        c.save()
        if (horizontal) c.clipRect(left,y,right,bottom) else c.clipRect(x,top,right,bottom)
        a.draw(c,frame,x,y,propPaint(p,second))
        c.restore()
    }

    /** Skip repeating the same path clip for every actor, bomb and pickup. */
    fun liveContacts(c: Canvas, draw: () -> Unit) {
        val restoreTo = c.save()
        try {
            c.clipPath(liveContactReceiver)
            draw()
        } finally {
            c.restoreToCount(restoreTo)
        }
    }

    private val silhouette = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = LightingColorFilter(0,Color.rgb(25,18,19))
    }
    private val projection = android.graphics.Matrix()
    private val values = floatArrayOf(1f,0f,0f,0f,1f,0f,0f,0f,1f)
    // Keep the support point fixed while compressing the actor's actual current
    // alpha silhouette onto the floor away from the combined visible lights.
    private fun project(c: Canvas, art: Anim, frame: Int, sx: Float, sy: Float, x: Float, y: Float) {
        val dx = if (actorsReact) cast.x else 2.6f
        val dy = if (actorsReact) cast.y else 1.5f
        val strength = maxOf(kotlin.math.abs(dx),kotlin.math.abs(dy))
        if (strength < .3f) return
        values[0]=.85f
        values[1]=-dx*.155f
        values[4]=-dy*.155f
        projection.setValues(values)
        val count = c.save()
        c.translate(x,y)
        c.concat(projection)
        c.translate(-x,-y)
        silhouette.alpha = (strength*21f).toInt().coerceAtMost(88)
        art.draw(c,frame,sx,sy,silhouette)
        c.restoreToCount(count)
    }
    private val soot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader=RadialGradient(0f,0f,1f,intArrayOf(0xe51b100b.toInt(),0xb8321e13.toInt(),0x0034241d),
            floatArrayOf(0f,.46f,1f),Shader.TileMode.CLAMP)
    }
    @Suppress("DEPRECATION")
    fun aftermath(c: Canvas, history: BlastResidue, offset: Float) {
        for (m in history.marks) {
            val age=m.age+offset
            if (age < .24f || age >= BlastResidue.LIFE ||
                c.quickReject(m.x-12,m.y-16,m.x+12,m.y+12,Canvas.EdgeType.AA)) continue
            val fade = (1-age/BlastResidue.LIFE) * minOf(1f,(age-.24f)*4f)
            val count=c.save()
            c.translate(m.x,m.y)
            c.rotate(m.seed*1.41f)
            c.scale(8.5f,6.1f)
            soot.alpha=(164*fade).toInt()
            c.drawCircle(0f,0f,1f,soot)
            c.restoreToCount(count)
            if (age >= 1.48f) continue
            for (i in 0..2) {
                val t=(age-.38f-.086f*i)/.92f
                if (t<=0f || t>=1f) continue
                val drift=((m.seed shr (i*2) and 3)-1.5f)
                val save=c.save()
                c.translate(m.x+drift*(1.2f+2*t),m.y-7*t+i-1f)
                c.scale(2f+4*t,1.6f+4.7f*t)
                haze.alpha=(188*t*(1-t)).toInt()
                c.drawCircle(0f,0f,1f,haze)
                c.restoreToCount(save)
            }
            for (i in 0..7) {
                val phase = (m.seed+i*67) and 255
                val t = (age-.27f)/( .56f+phase/512f)
                if (t<=0f || t>=1f) continue
                val dx = ((phase and 15)-7.5f)*.72f
                val dy = ((phase shr 4)-7.5f)*.47f
                ember.color=Color.rgb(255,110+(phase and 63),28)
                ember.alpha=(208*(1-t)).toInt()
                c.drawCircle(m.x+dx*(.8f+.36f*t),m.y+dy-1.45f*t,.13f+.23f*(1-t),ember)
            }
        }
    }

    fun actorContact(c: Canvas, art: Anim, frame: Int, spriteX: Float, spriteY: Float,
                     fallbackY: Float, fallbackRx: Float) {
        val foot = art.groundFootprint(frame)
        if (foot == null) {
            contact(c, spriteX, fallbackY, fallbackRx, 2.2f, actorsReact)
        } else {
            // Share the actor's origin, including subpixel placement for HD strips.
            val x = art.origin(spriteX, art.ax) + foot.x
            val y = art.origin(spriteY, art.ay) + foot.y
            val ry = (foot.radius * .38f).coerceIn(1.45f, 2.25f)
            contact(c, x, y, foot.radius, ry, actorsReact)
            project(c,art,frame,spriteX,spriteY,x,y)
        }
    }

    /** Draw under the liveContacts scope so props never shade solid surfaces. */
    fun propContact(c: Canvas, x: Float, y: Float, rx: Float, ry: Float) =
        contact(c, x, y, rx, ry, actorsReact)

    @Suppress("DEPRECATION") // EdgeType overload keeps Android 7 compatibility.
    private fun contact(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, directed: Boolean = false, solid: Boolean = false) {
        // Cover both penumbra and core plus a conservative antialias margin.
        // Canvas performs the rejection after the exact stock camera transform.
        val dx = rx * 1.38f + if (directed) 6f else 3f
        val dy = ry * 1.22f + if (directed) 6f else 3f
        if (c.quickReject(x - dx, y - dy, x + dx, y + dy, Canvas.EdgeType.AA)) return
        // Local bounce softens object shadows without detaching their contact edge.
        val bounce = if (lights.isEmpty()) 0 else field.energyAt(x,y)/2
        c.save()
        // Broad cast penumbra, then core directly beneath the object's footing.
        var shadeX = 2.6f
        var shadeY = 1.5f
        if (directed && lights.isNotEmpty()) {
            field.projectCast(cast, lights, x, y, solid, blocker)
            shadeX = cast.x
            shadeY = cast.y
        }
        c.translate(x+shadeX,y+shadeY)
        c.scale(rx*1.38f,ry*1.22f)
        shadow.alpha=170-bounce
        c.drawCircle(0f,0f,1f,shadow)
        c.restore()
        c.save()
        c.translate(x+.65f,y)
        c.scale(rx,ry)
        shadow.alpha=238-bounce
        c.drawCircle(0f,0f,1f,shadow)
        c.restore()
    }
}
