package app.mnemo

import androidx.compose.ui.graphics.Color
import app.mnemo.ui.theme.LightPalette
import app.mnemo.ui.theme.OledPalette
import app.mnemo.ui.theme.Palette
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

/** Text colours must stay readable (WCAG AA, 4.5:1) on every ground they are drawn on. */
class PaletteContrastTest {
    private fun channel(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun Palette.check(name: String) {
        val texts = mapOf("text" to text, "text2" to text2, "limeText" to limeText, "success" to success, "danger" to danger)
        val grounds = mapOf("background" to background, "surface" to surface, "surface2" to surface2)
        texts.forEach { (t, fg) ->
            grounds.forEach { (g, bg) ->
                val r = contrast(fg, bg)
                assertTrue(r >= 4.5, "$name: $t on $g is ${"%.2f".format(r)}:1, below 4.5:1")
            }
        }
    }

    @Test
    fun lightPaletteTextIsReadable() = LightPalette.check("light")

    @Test
    fun darkPaletteTextIsReadable() = OledPalette.check("dark")
}
