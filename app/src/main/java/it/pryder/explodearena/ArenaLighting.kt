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
    private val bounds = RectF(0f,0f,field.width*ArenaLightField.SAMPLE.toFloat(),
        field.height*ArenaLightField.SAMPLE.toFloat())
    private val lights = ArrayList<ArenaLightField.Light>(ArenaLightField.MAX_LIGHTS)
    private val lightPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f,0f,1f,intArrayOf(Color.argb(166,25,16,10),
            Color.argb(82,34,22,15),Color.TRANSPARENT),floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
    }
    private var drawTick = -1

    private fun blocked(x: Int, y: Int): Boolean =
        x !in 0 until level.gridW || y !in 0 until level.gridH || occluders[y*level.gridW+x]

    fun ground(c: Canvas, g: Game) {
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
        val tick=(g.time*16f).toInt()
        if(drawTick!=tick || changed) {
            lights.clear()
            for (flame in g.flames) {
                if (flame.kind!="flame_center") continue
                val p=(1f-flame.t/Game.FLAME_TIME).coerceIn(0f,1f)
                if(p>.1f) lights.add(ArenaLightField.Light(flame.cx*16+8f,flame.cy*16+8f,49,(73*p).toInt()))
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
            }
            // Smaller emitters along the active arms add a soft local bloom
            // outside the sprite. They use the same occlusion and maximum
            // blend, so intersections can't stack and bleach the fire.
            for (flame in g.flames) {
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
                if(flame.kind=="flame_center") continue
                val p=(1f-flame.t/.44f).coerceIn(0f,1f)
                if(p>.22f) lights.add(ArenaLightField.Light(flame.cx*16+8f,flame.cy*16+8f,26,(35*p).toInt()))
            }
            for (bomb in g.bombs) {
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
                if(!bomb.remote) lights.add(ArenaLightField.Light(bomb.x,bomb.y,29,40))
            }
            if(lights.isNotEmpty()) {
                field.render(lights,receiveFaces=true,blocked=::blocked)
                bitmap.setPixels(field.pixels,0,field.width,0,0,field.width,field.height)
            }
            drawTick=tick
        }
    }

    fun structureContact(c: Canvas, g: Game) {
        // Draw onto sand before live props and light, never over nearby walls.
        c.save()
        c.clipPath(groundReceiver)
        for (cy in 0 until level.gridH) for (cx in 0 until level.gridW) {
            if (!g.brickVisibleAt(cx, cy)) continue
            if (steelWorks && level.isSteelBrick(cx, cy)) contact(c, cx*16f+9.5f, cy*16f+13.1f, 6.9f, 3.05f)
            else contact(c, cx*16f+8.75f, cy*16f+11.6f, 6.5f, 3.7f)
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

    fun actorContact(c: Canvas, art: Anim, frame: Int, spriteX: Float, spriteY: Float,
                     fallbackY: Float, fallbackRx: Float) {
        val foot = art.groundFootprint(frame)
        if (foot == null) {
            contact(c, spriteX, fallbackY, fallbackRx, 2.2f)
        } else {
            // Snap to the sprite's actual destination before projecting; using
            // the unsnapped mover position can detach the boot by one pixel.
            val x = (spriteX - art.ax).toInt() + foot.x
            val y = (spriteY - art.ay).toInt() + foot.y
            val ry = (foot.radius * .38f).coerceIn(1.45f, 2.25f)
            contact(c, x, y, foot.radius, ry)
        }
    }

    /** Draw under the liveContacts scope so props never shade solid surfaces. */
    fun propContact(c: Canvas, x: Float, y: Float, rx: Float, ry: Float) =
        contact(c, x, y, rx, ry)

    @Suppress("DEPRECATION") // EdgeType overload keeps Android 7 compatibility.
    private fun contact(c: Canvas, x: Float, y: Float, rx: Float, ry: Float) {
        // Cover both penumbra and core plus a conservative antialias margin.
        // Canvas performs the rejection after the exact stock camera transform.
        val dx = rx * 1.38f + 3f
        val dy = ry * 1.22f + 3f
        if (c.quickReject(x - dx, y - dy, x + dx, y + dy, Canvas.EdgeType.AA)) return
        // Local bounce softens object shadows without detaching their contact edge.
        val bounce = if (lights.isEmpty()) 0 else field.energyAt(x,y)/2
        c.save()
        // Broad cast penumbra, then core directly beneath the object's footing.
        c.translate(x+2.6f,y+1.5f)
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
