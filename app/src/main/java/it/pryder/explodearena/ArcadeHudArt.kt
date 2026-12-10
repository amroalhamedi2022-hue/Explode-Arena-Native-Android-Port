package it.pryder.explodearena

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.io.IOException
import kotlin.math.min

/** First-arena only. Authored sprites are separate from live text, state, and input. */
internal class ArcadeHudArt private constructor(
    private val socket: Bitmap,
    private val thumb: Bitmap,
    private val action: Bitmap,
) {
    private val color = Paint(Paint.ANTI_ALIAS_FLAG)
    private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val texture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val direction = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val area = RectF()
    private val sprite = Rect()
    private val cream = Color.rgb(247, 236, 214)
    private val amber = Color.rgb(245, 194, 115)
    private val muted = Color.rgb(201, 187, 163)

    private fun blit(c: Canvas, bitmap: Bitmap, x: Float, y: Float, r: Float, alpha: Int) {
        area.set(x-r, y-r, x+r, y+r)
        texture.alpha = alpha
        c.drawBitmap(bitmap, null, area, texture)
    }
    private fun fitted(c: Canvas, text: String, box: HudBox, baseline: Float, size: Float, ink: Int) {
        type.color = ink
        type.textSize = size
        val limit = box.width * .86f
        val measured = type.measureText(text)
        if (measured > limit && measured > 0f) type.textSize = size * limit / measured
        c.drawText(text, box.centerX - type.measureText(text) * .5f, baseline, type)
    }
    private fun panel(c: Canvas, box: HudBox, background: Int) {
        color.color = background
        val r = min(box.width, box.height) * .17f
        c.drawRoundRect(box.left, box.top, box.right, box.bottom, r, r, color)
    }
    private fun metric(c: Canvas, box: HudBox, label: String, value: String) {
        panel(c, box, Color.rgb(44, 39, 33))
        fitted(c, label, box, box.top + box.height * .33f, box.height * .25f, amber)
        fitted(c, value, box, box.top + box.height * .82f, box.height * .42f, cream)
    }
    private fun capsule(c: Canvas, box: HudBox, value: String) {
        panel(c, box, Color.rgb(31, 29, 26))
        fitted(c, value, box, box.top + box.height * .65f, box.height * .42f, muted)
    }

    fun header(c: Canvas, width: Float, height: Float, m: ArcadeHudLayout, g: Game) {
        val h = g.human
        color.color = Color.rgb(22, 21, 19)
        c.drawRect(0f, m.top, width, height, color)
        color.color = Color.rgb(110, 84, 55)
        c.drawRect(0f, m.top, width, m.top + (width * .004f).coerceAtLeast(1f), color)
        metric(c, m.lives, "LIVES", maxOf(h.lives, 0).toString())
        metric(c, m.keys, "KEYS", h.keys.sorted().joinToString(" ").ifEmpty { "—" })
        metric(c, m.score, "SCORE", h.score.toString())
        capsule(c, m.life, "LIFE  " + "LIFE".mapIndexed { i, ch -> if (h.letters[i]) ch else '·' }.joinToString(" "))
        capsule(c, m.bombs, "BOMBS ${h.maxBombs}")
        capsule(c, m.range, "RANGE ${h.range}")
        capsule(c, m.speed, "SPEED ${if (h.speed > Original.BASE_SPEED) 2 else 1}")
        if (!g.roundConcluded) {
            panel(c, m.menu, if (g.paused) Color.rgb(45, 39, 32) else Color.rgb(79, 62, 41))
            fitted(c, if (g.paused) "PAUSED" else "PAUSE", m.menu,
                m.menu.centerY + m.menu.height * .13f, m.menu.height * .36f, if (g.paused) muted else cream)
        }
    }

    fun detonate(c: Canvas, box: HudBox) {
        panel(c, box, Color.rgb(112, 66, 36))
        fitted(c, "DETONATE", box, box.centerY + box.height * .13f, box.height * .32f, cream)
    }

    fun pause(c: Canvas, width: Float, arenaHeight: Float): ArcadePauseLayout {
        val layout = ArcadeHudLayout.pause(width, arenaHeight)
        val card = layout.card
        color.color = Color.argb(158, 11, 9, 7)
        c.drawRect(0f, 0f, width, arenaHeight, color)
        panel(c, card, Color.rgb(40, 34, 28))
        fitted(c, "GAME PAUSED", card, card.top + card.height * .32f, card.height * .15f, cream)
        fitted(c, "Leave this run or keep playing?", card, card.top + card.height * .51f, card.height * .092f, muted)
        panel(c, layout.leave, Color.rgb(61, 50, 38))
        panel(c, layout.resume, Color.rgb(112, 79, 40))
        fitted(c, "LEAVE", layout.leave, layout.leave.centerY + layout.leave.height * .12f, layout.leave.height * .37f, cream)
        fitted(c, "RESUME", layout.resume, layout.resume.centerY + layout.resume.height * .12f, layout.resume.height * .37f, cream)
        return layout
    }

    fun controls(c: Canvas, points: TouchControls, input: JoystickInput, enabled: Boolean, bombIcon: Anim, clock: Float) {
        val (x, y, r) = points.stick
        if (r <= 0f) return
        blit(c, socket, x, y, r, if (enabled) 255 else 116)
        if (enabled) input.direction?.let {
            val d = r * .914f
            direction.color = amber
            direction.strokeWidth = r * .044f
            area.set(x-d,y-d,x+d,y+d)
            c.drawArc(area, it.ordinal * 90f - 104f, 28f, false, direction)
        }
        blit(c, thumb, x + if (enabled) input.knobX * r else 0f,
            y + if (enabled) input.knobY * r else 0f, r * .418f, if (enabled) 255 else 132)

        val (bx, by, br) = points.bomb
        blit(c, action, bx, by, br, if (enabled) 255 else 116)
        val ir = br * .67f
        sprite.set((bx-ir).toInt(),(by-ir).toInt(),(bx+ir).toInt(),(by+ir).toInt())
        texture.alpha = if (enabled) 255 else 114
        bombIcon.drawIn(c, (clock * 3).toInt(), sprite, texture)
    }

    companion object {
        private const val SIZE = 256
        fun load(am: AssetManager): ArcadeHudArt? {
            val files = listOf("socket", "cap", "action")
            val parts = ArrayList<Bitmap>(files.size)
            try {
                for (name in files) {
                    val file = "hud/arcade01/$name.png"
                    val bounds = BitmapFactory.Options().apply { inScaled = false; inJustDecodeBounds = true }
                    am.open(file).use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth != SIZE || bounds.outHeight != SIZE || bounds.outMimeType != "image/png") break
                    val opts = BitmapFactory.Options().apply { inScaled = false }
                    val image = am.open(file).use { BitmapFactory.decodeStream(it, null, opts) } ?: break
                    if (!image.hasAlpha()) { image.recycle(); break }
                    parts.add(image)
                }
            } catch (_: IOException) { /* Keep stock HUD when the optional art pack is incomplete. */ }
            if (parts.size == 3) return ArcadeHudArt(parts[0], parts[1], parts[2])
            parts.forEach(Bitmap::recycle)
            return null
        }
    }
}
