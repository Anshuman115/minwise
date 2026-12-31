package app.minwise.kit

import android.content.ActivityNotFoundException
import android.content.Context
import android.util.Log
import android.widget.Toast

/** For what happens where Minwise has no screen of its own to say it on. */
fun Context.tell(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

/** Opens a page of the phone or another app. Says [otherwise] when there is none that can, and returns false. */
fun Context.launching(otherwise: String?, start: () -> Unit): Boolean = try {
    start()
    true
} catch (e: ActivityNotFoundException) {
    Log.w("Minwise", "Nothing opens this", e)
    otherwise?.let(::tell)
    false
}
