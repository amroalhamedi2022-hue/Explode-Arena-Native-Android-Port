package it.pryder.explodearena

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Run alongside MeadowGateRegistration.kt from the repository root.
 * Optional output path writes a static 4x control / registered / cleared crop. */
fun main(args: Array<String>) {
    fun load(path: String) = ImageIO.read(File("app/src/main/assets/$path.png"))
    val map = load("levels/hd/lvl003")
    val gate = load("anim/hd/arcade01/faithful-doors/door_h")
    val rock = load("levels/hd/lvl003/fieldstone-weathered")
    val proof = BufferedImage(400, 3 * 284, BufferedImage.TYPE_INT_RGB)
    fun render(row: Int, cleared: Boolean) {
        val g = proof.createGraphics()
        g.translate(-400, row * 284 - 620)
        g.clipRect(400, 620, 400, 284)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(map, 0, 0, null)
        val frame = if (cleared) 384 else 0
        g.drawImage(gate, 560, 688, 656, 784, frame, 0, frame + 192, 192, null)
        if (!cleared) for ((x, y) in listOf(8 to 12, 9 to 12, 10 to 12, 9 to 13)) {
            g.drawImage(rock, x * 64, y * 64, 64, 64, null)
        }
        g.dispose()
    }
    render(0, false)
    with(MeadowGateRegistration) {
        val patch = map.getRGB(LEFT, TOP, WIDTH, HEIGHT, null, 0, WIDTH)
        align(patch)
        for (i in patch.indices) {
            val x = LEFT + i % WIDTH
            val y = TOP + i / WIDTH
            if (x !in 400..746 || y !in 677..847) check(patch[i] == map.getRGB(x,y))
        }
        map.setRGB(LEFT, TOP, WIDTH, HEIGHT, patch, 0, WIDTH)
    }
    fun blue(x: Int, y: Int) = (map.getRGB(x,y) and 255) > ((map.getRGB(x,y) shr 16) and 255)
    for (x in 550..665) check(blue(x, 723) == (x !in 576..639)) { "Jamb at $x" }
    for (x in 520..690) {
        val color = map.getRGB(x, 780)
        check((color shr 8 and 255) > (color and 255)) { "Sill at $x" }
    }
    render(1, false)
    render(2, true)
    if (args.isNotEmpty()) ImageIO.write(proof, "png", File(args.single()))
    println("PASS courtyard jambs, clear grass row and unchanged surrounding terrain")
}
