package app.mnemo.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

actual fun shrinkPhoto(
    bytes: ByteArray,
    maxSide: Int,
): ByteArray {
    // Decode at a reduced size straight away: a 50 MP photo would not fit in memory whole.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0) error("That file isn't a picture Mnemo can read.")
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val decoded =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("That file isn't a picture Mnemo can read.")
    val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
    // Phone cameras store "rotate me" in EXIF instead of turning the pixels.
    val degrees =
        runCatching {
            when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
    val m =
        Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees)
        }
    val out = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
    return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

@Composable
actual fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): PhotoPicker {
    val scope = rememberCoroutineScope()
    val shot = remember { File(File(appContext.cacheDir, "photos").apply { mkdirs() }, "card-photo.jpg") }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            scope.launch {
                val bytes = if (ok) withContext(Dispatchers.IO) { shot.takeIf { it.exists() }?.readBytes() } else null
                onPicked(bytes)
            }
        }
    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            scope.launch {
                val bytes =
                    uri?.let {
                        withContext(Dispatchers.IO) { appContext.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } }
                    }
                onPicked(bytes)
            }
        }
    return PhotoPicker(
        takePhoto = {
            val uri = FileProvider.getUriForFile(appContext, appContext.packageName + ".updates", shot)
            camera.launch(uri)
        },
        choosePhoto = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}
