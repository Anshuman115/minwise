package app.minwise.gate

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.minwise.data.Apps
import app.minwise.data.Store
import app.minwise.data.verdictFor
import app.minwise.engine.Close
import app.minwise.guard.Hush
import app.minwise.kit.Look
import app.minwise.kit.MinwiseTheme
import app.minwise.kit.launching
import app.minwise.kit.tell
import app.minwise.ui.MainActivity

/** Stands in front of a closed app. It leaves the app only through a pass, and never back into it otherwise. */
class GateActivity : ComponentActivity() {
    private var model by mutableStateOf<GateModel?>(null)
    private val hush by lazy { Hush(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (!take(intent)) return
        val blurs = blurBehind()
        setContent {
            MinwiseTheme(Look.gate) {
                BackHandler(onBack = ::notNow)
                model?.let { GateScreen(it, blurs, onOpen = ::openApp, onNotNow = ::notNow, onFocus = ::backToFocus) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    /** Blurs the app behind the card. False where the phone cannot, or saves power: the card then stands on a darker ground. */
    private fun blurBehind(): Boolean {
        if (Build.VERSION.SDK_INT < 31 || !windowManager.isCrossWindowBlurEnabled) return false
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply { blurBehindRadius = (BLUR_DP * resources.displayMetrics.density).toInt() }
        return true
    }

    override fun onStart() {
        super.onStart()
        // The app behind stays on screen, and would play on.
        hush.set(true)
    }

    override fun onStop() {
        super.onStop()
        hush.set(false)
        // Once the user is somewhere else the check in is over. The screen turning off is not somewhere else.
        val awake = getSystemService(PowerManager::class.java).isInteractive
        if (awake && !isChangingConfigurations) {
            model?.leave()
            finish()
        }
    }

    private fun take(intent: Intent): Boolean {
        val target = intent.getStringExtra(TARGET)
        if (target == null) {
            finish()
            return false
        }
        model = GateModel.of(target, Apps.name(this, target))
        return true
    }

    private val isOver: Boolean get() = intent.getBooleanExtra(OVER, false)

    /** Ends the check in and goes where [go] leads. A second tap on the way out does nothing. */
    private fun leave(go: (target: String) -> Unit) {
        val target = model?.target
        if (isFinishing || target == null) return
        GateModel.end()
        go(target)
        finish()
    }

    /** The app is right below when the guard put the Gate up, so it comes back exactly as it was. */
    private fun openApp() = leave { target ->
        if (isOver) return@leave
        val app = packageManager.getLaunchIntentForPackage(target)
        val otherwise = "${Apps.name(this, target)} could not be opened."
        if (app == null) tell(otherwise) else launching(otherwise) { startActivity(app) }
    }

    private fun notNow() = leave { target ->
        // With only its feeds closed the app itself is open, so there is something to go back to.
        if (isOver && Store.now.verdictFor(target, System.currentTimeMillis()).close == Close.ALL) {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun backToFocus() = leave {
        startActivity(MainActivity.atFocus(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private const val TARGET = "target"
        private const val OVER = "over"
        private const val BLUR_DP = 24

        /** From the guard, on top of the closed app. */
        fun over(context: Context, target: String): Intent = direct(context, target).putExtra(OVER, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        /** From Minwise itself. */
        fun direct(context: Context, target: String): Intent = Intent(context, GateActivity::class.java).putExtra(TARGET, target)
    }
}
