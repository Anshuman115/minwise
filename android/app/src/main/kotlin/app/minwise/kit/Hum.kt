package app.minwise.kit

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition.PRIMITIVE_TICK
import android.os.Vibrator
import kotlinx.coroutines.delay

private const val EVERY_MS = 150L

/** Out of 1, where 0 can only just be felt. */
private const val TICK_SCALE = .1f

/** For a phone without that tick: how long the motor runs, and how hard out of 255. */
private const val TAP_MS = 10L
private const val TAP_STRENGTH = 20

/**
 * Soft ticks, barely there, until it is cancelled. The motor rests between them, because one that keeps running feels
 * strong at any strength. They follow the touch vibration setting of the phone. A phone that knows only one strength
 * stays still, because that one is not soft.
 */
suspend fun Context.hum() {
    val vibrator = getSystemService(Vibrator::class.java)
    val tick = vibrator.softTick() ?: return
    val touch = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()
    while (true) {
        @Suppress("DEPRECATION")
        vibrator.vibrate(tick, touch)
        delay(EVERY_MS)
    }
}

private fun Vibrator.softTick(): VibrationEffect? = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && areAllPrimitivesSupported(PRIMITIVE_TICK) ->
        VibrationEffect.startComposition().addPrimitive(PRIMITIVE_TICK, TICK_SCALE).compose()
    hasAmplitudeControl() -> VibrationEffect.createOneShot(TAP_MS, TAP_STRENGTH)
    else -> null
}
