package app.minwise.gate

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.minwise.data.Store
import app.minwise.data.use24Hours
import app.minwise.data.verdictFor
import app.minwise.data.withLeave
import app.minwise.engine.Close
import app.minwise.ui.MainActivity
import app.minwise.ui.MinwiseTheme

/** Stands in front of a closed app. It leaves the app only through a pass, and never back into it otherwise. */
class GateActivity : ComponentActivity() {
    private val model: GateModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        use24Hours = DateFormat.is24HourFormat(this)
        if (!take(intent)) return
        setContent {
            MinwiseTheme {
                BackHandler(onBack = ::notNow)
                GateScreen(model, onOpen = ::openApp, onNotNow = ::notNow, onFocus = ::backToFocus)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    override fun onStop() {
        super.onStop()
        // Once the user is somewhere else the check in is over. The screen turning off is not somewhere else.
        val awake = getSystemService(PowerManager::class.java).isInteractive
        if (awake && !isChangingConfigurations) finish()
    }

    private fun take(intent: Intent): Boolean {
        val target = intent.getStringExtra(TARGET)
        if (target == null) {
            finish()
            return false
        }
        model.open(target)
        return true
    }

    private val isOver: Boolean get() = intent.getBooleanExtra(OVER, false)

    /** The app is right below when the guard put the Gate up, so it comes back exactly as it was. */
    private fun openApp() {
        if (!isOver) packageManager.getLaunchIntentForPackage(model.target)?.let(::startActivity)
        finish()
    }

    private fun notNow() {
        val target = model.target
        val now = System.currentTimeMillis()
        val close = Store.now.verdictFor(target, now).close
        if (close != Close.NONE) Store.update { it.withLeave(target, now) }
        // With only its feeds closed the app itself is open, so there is something to go back to.
        if (isOver && close == Close.ALL) {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    private fun backToFocus() {
        startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.OPEN_FOCUS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private const val TARGET = "target"
        private const val OVER = "over"

        /** From the guard, on top of the closed app. */
        fun over(context: Context, target: String): Intent = direct(context, target).putExtra(OVER, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        /** From Minwise itself. */
        fun direct(context: Context, target: String): Intent = Intent(context, GateActivity::class.java).putExtra(TARGET, target)
    }
}
