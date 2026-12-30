package app.minwise.guard

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Pauses what plays under a window of Minwise. Taking the audio focus pauses a player, giving it back lets it play again. */
class Hush(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setOnAudioFocusChangeListener({ change -> if (change < 0) again() }, main)
        .build()
    private val ask = Runnable { audio.requestAudioFocus(focus) }
    private var on = false
    private var retries = 0

    fun set(on: Boolean) {
        if (on == this.on) return
        this.on = on
        main.removeCallbacks(ask)
        retries = 0
        if (on) ask.run() else audio.abandonAudioFocusRequest(focus)
    }

    /** A player that is still starting takes the focus back. A few more tries outlast it, without a fight that never ends. */
    private fun again() {
        if (!on || retries == TRIES) return
        retries++
        main.postDelayed(ask, AGAIN_MS)
    }

    private companion object {
        const val TRIES = 3
        const val AGAIN_MS = 500L
    }
}
