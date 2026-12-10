package it.pryder.explodearena

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** Draw-only pass; this never feeds light or shadow into collision, movement or AI. */
internal class ArenaLighting(private val level: Level) {
    private val field = ArenaLightField(level.width,level.height)
    private val bitmap = Bitmap.createBitmap(field.width,field.height,Bitmap.Config.ARGB_8888)
    private val bounds = RectF(0f,0f,field.width*ArenaLightField.SAMPLE.toFloat(),
        field.height*ArenaLightField.SAMPLE.toFloat())
    private val lights = ArrayList<ArenaLightField.Light>(ArenaLightField.MAX_LIGHTS)
    private val lightPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f,0f,1f,intArrayOf(Color.argb(110,19,14,10),
            Color.argb(60,26,19,13),Color.TRANSPARENT),floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
    }
    private var drawTick = -1

    fun ground(c: Canvas, g: Game) {
        val tick=(g.time*16f).toInt()
        if(drawTick!=tick) {
            lights.clear()
            for (flame in g.flames) {
                if (flame.kind!="flame_center") continue
                val p=(1f-flame.t/Game.FLAME_TIME).coerceIn(0f,1f)
                if(p>.1f) lights.add(ArenaLightField.Light(flame.cx*16+8f,flame.cy*16+8f,48,(61*p).toInt()))
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
            }
            // Smaller emitters along the active arms add a soft local bloom
            // outside the sprite. They use the same occlusion and maximum
            // blend, so intersections can't stack and bleach the fire.
            for (flame in g.flames) {
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
                if(flame.kind=="flame_center") continue
                val p=(1f-flame.t/.44f).coerceIn(0f,1f)
                if(p>.22f) lights.add(ArenaLightField.Light(flame.cx*16+8f,flame.cy*16+8f,24,(28*p).toInt()))
            }
            for (bomb in g.bombs) {
                if(lights.size==ArenaLightField.MAX_LIGHTS) break
                if(!bomb.remote) lights.add(ArenaLightField.Light(bomb.x,bomb.y,29,40))
            }
            if(lights.isNotEmpty()) {
                field.render(lights) { x,y ->
                    level.cell(x,y)!=Level.FREE || g.doors.any { !it.open && it.cx==x && it.cy==y }
                }
                bitmap.setPixels(field.pixels,0,field.width,0,0,field.width,field.height)
            }
            drawTick=tick
        }
        if(lights.isNotEmpty()) {
            // Bilinear reconstruction provides a soft optical halo; the light
            // field itself stays behind sprites and outside the HUD.
            c.save()
            c.clipRect(0f,0f,level.width.toFloat(),level.height.toFloat())
            c.drawBitmap(bitmap,null,bounds,lightPaint)
            c.restore()
        }
    }

    fun contact(c: Canvas, x: Float, y: Float, rx: Float, ry: Float) {
        c.save()
        // Broad cast penumbra, then core directly beneath the object's footing.
        c.translate(x+2.6f,y+1.5f)
        c.scale(rx*1.38f,ry*1.22f)
        shadow.alpha=125
        c.drawCircle(0f,0f,1f,shadow)
        c.restore()
        c.save()
        c.translate(x+.65f,y)
        c.scale(rx,ry)
        shadow.alpha=205
        c.drawCircle(0f,0f,1f,shadow)
        c.restore()
    }
}
