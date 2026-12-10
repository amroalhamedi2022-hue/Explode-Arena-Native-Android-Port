package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.min

/**
 * One Arcade touch presentation. Status anchors and reference palettes come
 * from the original Adventure screenshot; touch actions are Android adapters.
 * This painter does not own simulation, input hit-testing or scene state.
 */
internal class UnifiedArcadeUi(assets: AssetManager) {
    val gold=Color.rgb(255,218,134)
    val rose=Color.rgb(246,180,227)
    val cyan=Color.rgb(155,239,248)
    private val silver=Color.rgb(220,225,207)
    private val matte=Color.rgb(25,21,37)
    private val edge=Color.rgb(88,74,108)
    private val active=Color.rgb(239,182,90)
    private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text=Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface=Typeface.create("sans-serif-condensed",Typeface.BOLD)
        textAlign=Paint.Align.CENTER
    }
    private val rect=RectF()
    private val src=Rect()
    private val dst=Rect()
    private val controls: Bitmap?= try {
        assets.open("hud/unified/controls.png").use {
            BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inScaled=false })
        }?.takeIf{it.width==512 && it.height==512 && it.hasAlpha()}
    } catch (_: java.io.IOException) { null }
    private var deckWidth=Float.NaN
    private var deckTop=Float.NaN
    private var deckBottom=Float.NaN
    private var deckShader: Shader?=null
    private var statusShader: Shader?=null

    fun caption(c: Canvas, value: String, cx: Float, top: Float, height: Float,
                maxWidth: Float, color: Int=silver, outlined: Boolean=true) {
        if(value.isEmpty() || height<=0 || maxWidth<=0) return
        text.textSize=height
        val measured=text.measureText(value)
        if (measured>maxWidth) text.textSize=height*maxWidth/measured
        val base=top-text.ascent()
        text.color=color
        if(outlined) text.setShadowLayer(text.textSize*.10f,0f,text.textSize*.073f,Color.BLACK)
        c.drawText(value,cx,base,text)
        if(outlined) text.clearShadowLayer()
    }

    fun item(c: Canvas, value:String, b: HudBox, selected:Boolean) {
        if(selected) {
            rect.set(b.left,b.top,b.right,b.bottom)
            p.color=Color.argb(142,24,17,36)
            c.drawRoundRect(rect,b.height*.13f,b.height*.13f,p)
            p.color=active
            c.drawRect(b.left,b.top+b.height*.21f,b.left+b.height*.13f,b.bottom-b.height*.21f,p)
        }
        caption(c,value,b.centerX,b.top+b.height*.03f,b.height*.74f,b.width*.91f,
            if(selected) gold else rose)
    }

    private fun skin(c: Canvas, index:Int, b:HudBox, opacity:Int=255): Boolean {
        val bitmap=controls ?: return false
        val x=(index%2)*256
        val y=(index/2)*256
        src.set(x,y,x+256,y+256)
        rect.set(b.left,b.top,b.right,b.bottom)
        p.color=Color.WHITE; p.alpha=opacity
        c.drawBitmap(bitmap,src,rect,p)
        p.alpha=255
        return true
    }

    fun button(c:Canvas, b:HudBox, value:String, armed:Boolean=false) {
        p.color=if(armed) Color.rgb(57,41,31) else matte
        rect.set(b.left,b.top,b.right,b.bottom)
        c.drawRoundRect(rect,b.height*.19f,b.height*.19f,p)
        skin(c,3,b,if(armed)255 else 155)
        p.color=if(armed) active else edge
        p.style=Paint.Style.STROKE; p.strokeWidth=maxOf(1f,b.height*.037f)
        c.drawRoundRect(rect,b.height*.19f,b.height*.19f,p)
        p.style=Paint.Style.FILL
        caption(c,value,b.centerX,b.top+b.height*.20f,b.height*.51f,b.width*.84f,if(armed)gold else silver,false)
    }

    private fun sprite(c:Canvas,a:Anim,frame:Int,x:Float,y:Float,side:Float) {
        dst.set((x-side*.5f).toInt(),(y-side*.5f).toInt(),(x+side*.5f).toInt(),(y+side*.5f).toInt())
        p.color=Color.WHITE
        a.drawIn(c,frame,dst,p)
    }

    fun arcade(c: Canvas, g:Game, assets:Assets, width:Float, height:Float, arena:Float, menu:HudBox) {
        if(deckWidth!=width || deckTop!=arena || deckBottom!=height) {
            deckWidth=width; deckTop=arena; deckBottom=height
            deckShader=LinearGradient(0f,arena,0f,height,intArrayOf(Color.rgb(29,22,41),Color.rgb(15,13,22)),
                null,Shader.TileMode.CLAMP)
            val unit=width/176f
            statusShader=LinearGradient(0f,arena-unit*19f,0f,arena,intArrayOf(Color.TRANSPARENT,Color.argb(170,13,10,20)),
                null,Shader.TileMode.CLAMP)
        }
        val u=width/176f
        p.shader=deckShader
        c.drawRect(0f,arena,width,height,p)
        p.shader=statusShader
        c.drawRect(0f,arena-u*19f,width,arena,p)
        p.shader=null
        p.color=Color.rgb(118,83,131)
        c.drawRect(0f,arena,width,arena+u*.51f,p)
        val h=g.human
        val row=arena-u*6.6f
        // Original status: LIFE/portrait at the left, capacity near x40, range near x88.
        "LIFE".forEachIndexed { i,ch ->
            caption(c,ch.toString(),(7.5f+i*4f)*u,arena-u*18f,5.4f*u,4f*u,
                if(h.letters[i]) gold else Color.rgb(166,170,146))
        }
        sprite(c,assets.character(h.character,h.color),0,5*u,row,9*u)
        for(i in 0 until 5) {
            p.color=if(i<h.lives) silver else Color.argb(106,192,181,182)
            c.drawRoundRect((13+i*3)*u,row-u*2.7f,(14.7f+i*3)*u,row+u*2.4f,u*.4f,u*.4f,p)
        }
        if(h.lives>5) caption(c,"+${h.lives-5}",30f*u,row-u*3.8f,5f*u,6f*u)
        sprite(c,assets.stagePlacedBomb(g.level,g.mode,"bomb_cross"),0,40*u,row,9.5f*u)
        caption(c,h.maxBombs.toString(),49*u,row-u*4.6f,6.4f*u,11*u)
        sprite(c,assets.stageBonus(g.level,g.mode,"bonus_fire_normal"),0,88*u,row,9.5f*u)
        caption(c,h.range.toString(),97*u,row-u*4.6f,6.4f*u,14*u)
        if(h.keys.isNotEmpty()) {
            sprite(c,assets.stageKey(g.level,g.mode),0,116*u,row,9.5f*u)
            caption(c,h.keys.sorted().joinToString(" "),130*u,row-u*4.6f,5.7f*u,22*u)
        }
        // Native ports expose score; keep it small on the same baseline.
        caption(c,h.score.toString(),161*u,row-u*4.6f,6.2f*u,29*u,color=gold)
        if(!g.roundConcluded) button(c,menu,"MENU")
    }

    fun stick(c:Canvas, stick:TouchPoint, input:JoystickInput, enabled:Boolean) {
        val (x,y,r)=stick
        val size=r*.83f
        val fade=if(enabled) 255 else 93
        if (!skin(c,0,HudBox(x-size,y-size,x+size,y+size),fade)) {
            p.color=matte
            c.drawCircle(x,y,size,p)
            p.color=edge
            p.style=Paint.Style.STROKE; p.strokeWidth=r*.026f
            c.drawCircle(x,y,size,p)
            p.style=Paint.Style.FILL
        }
        val kx=x+(if(enabled) input.knobX else 0f)*r
        val ky=y+(if(enabled) input.knobY else 0f)*r
        val k=r*.375f
        if (!skin(c,1,HudBox(kx-k,ky-k,kx+k,ky+k),fade)) {
            p.color=Color.rgb(71,56,88)
            c.drawCircle(kx,ky,k,p)
        }
        if(enabled) input.direction?.let { d->
            val a=java.lang.Math.toRadians((d.ordinal*90-90).toDouble())
            p.color=active
            c.drawCircle(x+(size*.91f*kotlin.math.cos(a)).toFloat(),
                y+(size*.91f*kotlin.math.sin(a)).toFloat(),maxOf(2f,r*.043f),p)
        }
    }

    fun bomb(c:Canvas, b:TouchPoint, art:Anim,frame:Int, alive:Boolean) {
        val (x,y,r)=b
        if(!skin(c,2,HudBox(x-r,y-r,x+r,y+r),if(alive)255 else 100)) {
            p.color=matte
            c.drawCircle(x,y,r,p)
            p.color=edge; p.style=Paint.Style.STROKE; p.strokeWidth=r*.035f
            c.drawCircle(x,y,r,p)
            p.style=Paint.Style.FILL
        }
        sprite(c,art,frame,x,y,r*1.31f)
    }

    fun pause(c:Canvas,w:Float,h:Float,ui:ArcadePauseLayout) {
        p.color=Color.argb(178,7,5,14)
        c.drawRect(0f,0f,w,h,p)
        val b=ui.card
        p.color=matte
        rect.set(b.left,b.top,b.right,b.bottom)
        c.drawRoundRect(rect,b.height*.09f,b.height*.09f,p)
        p.color=edge; p.style=Paint.Style.STROKE; p.strokeWidth=maxOf(1f,b.height*.012f)
        c.drawRoundRect(rect,b.height*.09f,b.height*.09f,p)
        p.style=Paint.Style.FILL
        caption(c,"PAUSED",b.centerX,b.top+b.height*.14f,b.height*.15f,b.width*.80f,gold)
        caption(c,"Return to the arena or exit",b.centerX,b.top+b.height*.36f,b.height*.086f,b.width*.86f,silver)
        button(c,ui.leave,"EXIT")
        button(c,ui.resume,"RESUME",armed=true)
    }
}
