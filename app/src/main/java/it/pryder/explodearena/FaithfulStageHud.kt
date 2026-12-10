package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/** Real match data, drawn only below the arena. No control or gameplay state is owned here. */
internal class FaithfulStageHud(assets: AssetManager) {
    private val material: Bitmap? = try {
        assets.open("hud/faithful01/blue-slate.png").use {
            BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inScaled=false })
        }?.takeIf { it.width==384 && it.height==256 }
    } catch (_: java.io.IOException) { null }
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect=RectF()
    private val chalk = Color.rgb(30,50,74)
    private val well = Color.rgb(16,28,45)
    private val deck = Color.rgb(20,33,52)

    private fun plate(c: Canvas, box: HudBox, body: Int, rim: Int, radius: Float) {
        rect.set(box.left,box.top,box.right,box.bottom)
        paint.color=body; paint.style=Paint.Style.FILL
        c.drawRoundRect(rect,radius,radius,paint)
        paint.color=rim; paint.style=Paint.Style.STROKE; paint.strokeWidth=radius*.30f
        c.drawRoundRect(rect,radius,radius,paint)
        paint.style=Paint.Style.FILL
    }

    private fun words(c: Canvas, font: OriginalBitmapText, box: HudBox, s: String, factor: Float) {
        val k=minOf(box.height * factor/font.height, box.width*.91f/maxOf(1f,font.measure(s)))
        font.draw(c,s,box.centerX,box.centerY-font.height*k*.5f,k,centered=true)
    }

    fun draw(c: Canvas, form: FaithfulStageHudLayout, height: Float, font: OriginalBitmapText, g: Game) {
        val bar=form.bar
        val radius=bar.height*.053f
        c.save()
        c.clipRect(0f,bar.top,bar.right,height)
        paint.color=deck
        c.drawRect(0f,bar.top,bar.right,height,paint)
        material?.let {
            paint.color=Color.WHITE
            paint.alpha=210
            rect.set(0f,bar.top,bar.right,height)
            c.drawBitmap(it,null,rect,paint)
            paint.alpha=255
        }
        paint.color=Color.rgb(69,111,146)
        c.drawRect(0f,bar.top,bar.right,bar.top+radius*.65f,paint)
        paint.color=Color.rgb(11,20,34)
        c.drawRect(0f,bar.bottom-radius*.50f,bar.right,bar.bottom+radius*.15f,paint)
        val p=g.human
        val keys=if(p.keys.isEmpty()) "-" else p.keys.sorted().joinToString(" ")
        val life="LIFE".mapIndexed { i,ch->if(p.letters[i]) ch else '-' }.joinToString("")
        val speed=if(p.speed>Original.BASE_SPEED) 2 else 1
        fun stat(box: HudBox, value: String) {
            plate(c,box,well,chalk,radius*.74f)
            words(c,font,box,value,.58f)
        }
        stat(form.lives,"VITE: ${maxOf(0,p.lives)}")
        stat(form.keys,"CHIAVI: $keys")
        stat(form.score,"PUNTI ${p.score}")
        stat(form.life,"LIFE $life")
        stat(form.gear,"B${p.maxBombs}    F${p.range}    V$speed")
        if (!g.roundConcluded) {
            plate(c,form.menu,Color.rgb(36,61,88),Color.rgb(76,114,146),radius)
            words(c,font,form.menu,"MENU",.48f)
        }
        c.restore()
    }

    fun actionSocket(c: Canvas, target: TouchPoint) {
        val (x,y,r)=target
        if (r<=0f) return
        paint.color=Color.argb(175,4,11,19)
        c.drawCircle(x,y+r*.08f,r,paint)
        paint.color=chalk
        c.drawCircle(x,y,r,paint)
        paint.color=well
        c.drawCircle(x,y,r*.91f,paint)
    }
}
