package android.graphics
class Bitmap
class Paint {
    enum class Style { FILL, STROKE }
    var style = Style.FILL
    var isAntiAlias = false
    var strokeWidth = 0f
    var isFilterBitmap = false
    var alpha = 255
    var xfermode: PorterDuffXfermode? = null
    var color = 0
}
object Color { fun argb(a:Int,r:Int,g:Int,b:Int):Int = (a shl 24) or (r shl 16) or (g shl 8) or b }
class Canvas {
    data class Circle(val x:Float,val y:Float,val radius:Float,val color:Int,val stroke:Float)
    val circles = mutableListOf<Circle>()
    data class SpriteSample(val name: String, val frame: Int, val x: Float, val y: Float)
    val spriteSamples = mutableListOf<SpriteSample>()
    val spriteCalls = mutableListOf<Pair<String,PorterDuff.Mode?>>()
    fun drawBitmap(b:Bitmap,x:Float,y:Float,p:Paint) {}
    fun drawCircle(x:Float,y:Float,r:Float,p:Paint) { circles += Circle(x,y,r,p.color,p.strokeWidth) }
}

object PorterDuff { enum class Mode { ADD } }
class PorterDuffXfermode(val mode: PorterDuff.Mode)
