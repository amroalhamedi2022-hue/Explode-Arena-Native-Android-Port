package it.pryder.explodearena

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF

/** Original 176-wide status coordinates; the black touch area is an Android-only adapter. */
internal class ArcadeReferenceUi(private val small: OriginalBitmapText, private val gold: OriginalBitmapText) {
    private val paint = Paint()
    private val uiPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val target = Rect()
    private val capBounds = RectF()
    private val capPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private fun icon(c: Canvas, a: Anim, x: Float, y: Float, size: Float) {
        target.set(x.toInt(),y.toInt(),(x+size).toInt(),(y+size).toInt())
        a.drawIn(c,0,target,paint)
    }

    fun status(c: Canvas, g: Game, assets: Assets, width: Float, arena: Float) {
        val u = width / 176f
        c.save()
        c.clipRect(0f,0f,width,arena)
        c.translate(0f,arena)
        c.scale(u,u)
        val h = g.human
        // No panel or tint over the world: use the original positions and sprite families.
        "LIFE".forEachIndexed { i, letter ->
            small.draw(c,letter.toString(),4f+i*4.5f,-27f,.71f,alpha=if(h.letters[i]) 255 else 145)
        }
        icon(c,assets.stageStatusPortrait(g),0f,-14f,13f)
        for (i in 0 until h.lives.coerceIn(0,5)) {
            val x=13f+i*3f
            paint.color=Color.rgb(45,43,36)
            c.drawRect(x-1f,-13f,x+3f,-3f,paint)
            paint.color=Color.rgb(241,239,209)
            c.drawRect(x,-12f,x+1.5f,-4f,paint)
        }
        icon(c,assets.stageBonus(g.level,g.mode,"bomb_cross"),33f,-14f,12f)
        small.draw(c,h.maxBombs.toString(),46f,-12f,.76f)
        icon(c,assets.stageBonus(g.level,g.mode,"bonus_fire_normal"),82f,-14f,12f)
        small.draw(c,h.range.toString(),95f,-12f,.76f)
        c.restore()
    }

    fun text(c: Canvas, b: HudBox, s: String, active: Boolean=false, muted: Boolean=false) {
        val font=if(active) gold else small
        val k=minOf(b.height*.42f/font.height,b.width*.88f/maxOf(1f,font.measure(s)))
        font.draw(c,s,b.centerX,b.centerY-font.height*k*.5f,k,true,if(muted) 145 else 255)
    }

    private fun ring(c: Canvas, x: Float, y: Float, r: Float, color: Int, stroke: Float) {
        uiPaint.style=Paint.Style.STROKE
        uiPaint.strokeWidth=stroke
        uiPaint.color=color
        c.drawCircle(x,y,r,uiPaint)
        uiPaint.style=Paint.Style.FILL
    }

    fun stick(c: Canvas, b: TouchPoint, input: JoystickInput, alive: Boolean, cap: Bitmap?) {
        val (x,y,r)=b
        if(r<=0f) return
        val engaged=alive && input.activePointer>=0
        val rim=Color.argb(if(alive) 165 else 75,154,149,134)
        ring(c,x,y,r*.84f,rim,maxOf(1f,r*.023f))
        // Show the command actually latched, including while crossing a diagonal.
        val direction = input.direction
        if (engaged && direction != null) {
            val angle = when (direction) {
                StickDirection.UP -> 270f
                StickDirection.RIGHT -> 0f
                StickDirection.DOWN -> 90f
                StickDirection.LEFT -> 180f
            }
            val radius = r * .93f
            uiPaint.style = Paint.Style.STROKE
            uiPaint.strokeWidth = maxOf(1f, r * .045f)
            uiPaint.color = Color.rgb(242, 194, 98)
            c.drawArc(x-radius, y-radius, x+radius, y+radius, angle-25f, 50f, false, uiPaint)
            uiPaint.style = Paint.Style.FILL
        }
        val kx=x+if(alive)input.knobX*r else 0f
        val ky=y+if(alive)input.knobY*r else 0f
        uiPaint.color=Color.rgb(31,30,27)
        val capR = r*.355f
        // The old software fill remains underneath (and is the missing-pack fallback).
        c.drawCircle(kx,ky,capR,uiPaint)
        if (cap != null && alive) {
            capBounds.set(kx-capR, ky-capR, kx+capR, ky+capR)
            c.drawBitmap(cap,null,capBounds,capPaint)
        }
        ring(c,kx,ky,capR,if(engaged) Color.rgb(231,188,94) else rim,maxOf(1f,r*.028f))
    }

    fun bomb(c: Canvas, b: TouchPoint, a: Anim, frame: Int, alive: Boolean) {
        val (x,y,r)=b
        if(r<=0f) return
        ring(c,x,y,r*.83f,Color.argb(if(alive) 165 else 75,154,149,134),maxOf(1f,r*.023f))
        val v=r*.66f
        target.set((x-v).toInt(),(y-v).toInt(),(x+v).toInt(),(y+v).toInt())
        a.drawIn(c,frame,target,paint)
    }
}
