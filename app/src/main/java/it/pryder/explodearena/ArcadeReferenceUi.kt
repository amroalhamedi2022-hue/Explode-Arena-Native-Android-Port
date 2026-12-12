package it.pryder.explodearena

import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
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

    // Normalized shaders are built once, even when the surface is resized.
    private val deckPaint = Paint(Paint.DITHER_FLAG).apply {
        shader = LinearGradient(0f,0f,0f,1f,
            intArrayOf(0xff34332e.toInt(),0xff222422.toInt(),0xff181b1c.toInt(),0xff0c0e10.toInt()),
            floatArrayOf(0f,.22f,.27f,1f),Shader.TileMode.CLAMP)
    }
    private val socketPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = RadialGradient(0f,0f,1f,
            intArrayOf(0xff323637.toInt(),0xff222629.toInt(),0xff101214.toInt(),0xff08090b.toInt()),
            floatArrayOf(0f,.56f,.91f,1f), Shader.TileMode.CLAMP)
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = .064f
        shader = LinearGradient(-.3f,-1f,.3f,1f,
            intArrayOf(0xffe7d1a5.toInt(),0xff877958.toInt(),0xff474539.toInt(),0xffa39878.toInt()),
            floatArrayOf(0f,.28f,.71f,1f),Shader.TileMode.CLAMP)
    }

    fun deck(c: Canvas, width: Float, top: Float, height: Float) {
        val strip = height - top
        if (strip <= 0f || width <= 0f) return
        val save = c.save()
        c.translate(0f, top)
        c.scale(width, strip)
        c.drawRect(0f,0f,1f,1f,deckPaint)
        uiPaint.color = Color.rgb(172,145,93)
        c.drawRect(0f,0f,1f,.0035f,uiPaint)
        uiPaint.color = Color.rgb(8,10,12)
        c.drawRect(0f,.235f,1f,.241f,uiPaint)
        uiPaint.color = Color.argb(74,182,177,147)
        c.drawRect(0f,.241f,1f,.244f,uiPaint)
        c.restoreToCount(save)
    }

    private fun socket(c: Canvas, x: Float, y: Float, radius: Float, alive: Boolean) {
        val save = c.save()
        c.translate(x,y)
        c.scale(radius,radius)
        uiPaint.color = Color.argb(125,0,0,0)
        c.drawCircle(0f,.04f,1.045f,uiPaint)
        c.drawCircle(0f,0f,1f,socketPaint)
        rimPaint.alpha = if (alive) 235 else 90
        c.drawCircle(0f,0f,.97f,rimPaint)
        c.restoreToCount(save)
    }

    fun action(c: Canvas, b: HudBox, label: String, armed: Boolean=false, muted: Boolean=false) {
        val radius = b.height*.27f
        val inset = maxOf(1f,b.height*.025f)
        uiPaint.color = if (armed) Color.rgb(75,47,20) else Color.rgb(22,24,25)
        c.drawRoundRect(b.left,b.top,b.right,b.bottom,radius,radius,uiPaint)
        uiPaint.style = Paint.Style.STROKE
        uiPaint.strokeWidth = inset
        uiPaint.color = when {
            muted -> Color.argb(92,152,150,143)
            armed -> Color.rgb(245,173,61)
            else -> Color.rgb(142,129,99)
        }
        c.drawRoundRect(b.left+inset,b.top+inset,b.right-inset,b.bottom-inset,radius,radius,uiPaint)
        uiPaint.style = Paint.Style.FILL
        text(c,b,label,armed,muted)
    }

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
        socket(c,x,y,r*.86f,alive)
        val mark = r*.66f
        uiPaint.color = Color.argb(if (alive) 128 else 44,212,201,168)
        for (i in 0..3) {
            val tx = if (i == 1) mark else if (i == 3) -mark else 0f
            val ty = if (i == 0) -mark else if (i == 2) mark else 0f
            c.drawCircle(x+tx, y+ty, r*.032f, uiPaint)
        }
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
        val capR = r*.355f
        uiPaint.color = Color.argb(111,0,0,0)
        c.drawCircle(kx,ky+r*.046f,capR*1.055f,uiPaint)
        uiPaint.color = Color.rgb(31,30,27)
        // The old software fill remains underneath (and is the missing-pack fallback).
        c.drawCircle(kx,ky,capR,uiPaint)
        if (cap != null && alive) {
            capBounds.set(kx-capR, ky-capR, kx+capR, ky+capR)
            c.drawBitmap(cap,null,capBounds,capPaint)
        }
        ring(c,kx,ky,capR,if(engaged) Color.rgb(231,188,94) else rim,maxOf(1f,r*.028f))
    }

    fun bomb(c: Canvas, b: TouchPoint, a: Anim, frame: Int, alive: Boolean, pulse: Float) {
        val (x,y,r)=b
        if(r<=0f) return
        socket(c,x,y,r*.86f,alive)
        val response = if (alive) pulse.coerceIn(0f,1f) else 0f
        if (response > 0f) ring(c,x,y,r*.9f,Color.argb((response*240).toInt(),255,194,79),r*.036f)
        val v=r*(.66f-.055f*response)
        target.set((x-v).toInt(),(y-v).toInt(),(x+v).toInt(),(y+v).toInt())
        a.drawIn(c,frame,target,paint)
    }
}
