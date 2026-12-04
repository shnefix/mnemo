package app.mnemo.platform

import androidx.compose.runtime.Composable
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

actual fun shrinkPhoto(
    bytes: ByteArray,
    maxSide: Int,
): ByteArray {
    val src = ImageIO.read(bytes.inputStream()) ?: error("That file isn't a picture Mnemo can read.")
    val scale = minOf(1.0, maxSide.toDouble() / maxOf(src.width, src.height))
    val w = (src.width * scale).toInt().coerceAtLeast(1)
    val h = (src.height * scale).toInt().coerceAtLeast(1)
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    out.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        drawImage(src, 0, 0, w, h, null)
        dispose()
    }
    return ByteArrayOutputStream().also { ImageIO.write(out, "jpg", it) }.toByteArray()
}

@Composable
actual fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): PhotoPicker {
    val pick = rememberFilePicker(listOf("jpg", "jpeg", "png", "webp")) { onPicked(it?.bytes) }
    return PhotoPicker(takePhoto = null, choosePhoto = pick)
}
