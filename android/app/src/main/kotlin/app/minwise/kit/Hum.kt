package app.minwise.kit

import android.content.Context
import android.media.AudioAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.awaitCancellation

/** Out of 255. */
private const val FAINT = 30

/**
 * A steady vibration, barely there, until it is cancelled. It follows the touch vibration setting of the phone. A phone
 * that knows only one strength stays still, because that one is not faint.
 */
suspend fun Context.hum() {
    val vibrator = getSystemService(Vibrator::class.java)
    if (!vibrator.hasAmplitudeControl()) return
    val touch = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()
    try {
        @Suppress("DEPRECATION")
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(1000), intArrayOf(FAINT), 0), touch)
        awaitCancellation()
    } finally {
        vibrator.cancel()
    }
}
