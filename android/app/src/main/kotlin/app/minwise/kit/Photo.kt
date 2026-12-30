package app.minwise.kit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.minwise.R
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The two photographs. They are darkened for the text on them, and the mountain ends in the ground of its page. */
enum class Photo(@DrawableRes private val tall: Int, @DrawableRes private val wide: Int) {
    PEAK(R.drawable.peak, R.drawable.peak_wide),
    WATER(R.drawable.water, R.drawable.water_wide);

    internal fun of(isWide: Boolean) = if (isWide) wide else tall
}

private val decoded = LruCache<Int, ImageBitmap>(2)

/** Kept in graphics memory where the system allows it. */
internal fun decodePhoto(context: Context, @DrawableRes id: Int, software: Boolean = false): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.resources, id)) { decoder, _, _ ->
        if (software) decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

@Composable
internal fun rememberPhoto(photo: Photo, isWide: Boolean): ImageBitmap? {
    val context = LocalContext.current
    val id = photo.of(isWide)
    val image by produceState(decoded[id], id) {
        value = decoded[id] ?: withContext(Dispatchers.IO) { decodePhoto(context, id).asImageBitmap() }.also { decoded.put(id, it) }
    }
    return image
}

/** [image] across the top. With [cover] it fills the box, else it keeps its shape and the ground goes on below it. */
internal fun Modifier.photo(image: ImageBitmap?, cover: Boolean) = if (image == null) this else drawBehind {
    val across = size.width / image.width
    val scale = if (cover) max(across, size.height / image.height) else across
    val wide = (image.width * scale).roundToInt()
    clipRect {
        drawImage(
            image, dstOffset = IntOffset(((size.width - wide) / 2).roundToInt(), 0),
            // One more row, so no seam shows where the photograph ends.
            dstSize = IntSize(wide, (image.height * scale).roundToInt() + 1.dp.roundToPx()),
        )
    }
}
