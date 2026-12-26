package app.minwise.kit

import android.graphics.ImageDecoder
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Constraints
import app.minwise.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val CaseAspect = 522f / 560

/** The part shared by the readout, pull, and hold. Its right edge appears above the blade. */
@Composable
fun Case(locked: Boolean, modifier: Modifier = Modifier) {
    InstrumentPhoto(if (locked) R.drawable.instrument_side_locked else R.drawable.instrument_side, CaseAspect, modifier)
}

@Composable
internal fun HeroCase(modifier: Modifier = Modifier) {
    InstrumentPhoto(R.drawable.instrument_hero, 1128f / 900, modifier)
}

@Composable
internal fun VoiceCase(id: String, modifier: Modifier = Modifier) {
    val image = when (id) {
        "straight" -> R.drawable.instrument_voice_straight
        "coach" -> R.drawable.instrument_voice_coach
        "dry" -> R.drawable.instrument_voice_dry
        "warm" -> R.drawable.instrument_voice_warm
        "sergeant" -> R.drawable.instrument_voice_sergeant
        "curious" -> R.drawable.instrument_voice_curious
        "future" -> R.drawable.instrument_voice_future
        else -> R.drawable.instrument_voice_calm
    }
    InstrumentPhoto(image, voiceAspect(id), modifier)
}

/** The width of the case in a voice's picture for each unit of its height. */
internal const val VoiceBody = 587f / 640

/** The coach's picture is wider than the case in it, by the cord that hangs out on the right. */
internal fun voiceAspect(id: String) = if (id == "coach") 875f / 640 else VoiceBody

@Composable
private fun InstrumentPhoto(@DrawableRes image: Int, aspect: Float, modifier: Modifier) {
    val resources = LocalResources.current
    BoxWithConstraints(modifier.aspectRatio(aspect), contentAlignment = Alignment.CenterStart) {
        val pixels = constraints.maxHeight
        val bitmap by produceState<ImageBitmap?>(null, image, pixels, resources) {
            if (pixels == Constraints.Infinity || pixels < 1) return@produceState
            value = withContext(Dispatchers.IO) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resources, image)) { decoder, info, _ ->
                    val h = minOf(pixels, info.size.height)
                    decoder.setTargetSize((h * info.size.width.toFloat() / info.size.height).roundToInt().coerceAtLeast(1), h)
                }.asImageBitmap()
            }
        }
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), alignment = Alignment.CenterStart, contentScale = ContentScale.Fit) }
    }
}
