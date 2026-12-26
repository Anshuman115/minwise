package app.minwise.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.minwise.guard.GuardService
import app.minwise.guard.Sessions
import app.minwise.guard.Usage

/** What the user has allowed Minwise to do. */
data class Access(val service: Boolean, val usage: Boolean, val notes: Boolean)

private fun readAccess(context: Context) =
    Access(serviceOn(context), Usage.hasAccess(context), Sessions.mayNotify(context))

private fun serviceOn(context: Context): Boolean {
    val mine = ComponentName(context, GuardService::class.java)
    val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    return on.split(':').any { ComponentName.unflattenFromString(it) == mine }
}

/** The current access, read again whenever the user comes back to Minwise. */
@Composable
fun rememberAccess(): Access {
    val context = LocalContext.current
    val running by GuardService.isRunning.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(readAccess(context)) }
    LaunchedEffect(running) { access = readAccess(context) }
    LifecycleResumeEffect(Unit) {
        access = readAccess(context)
        onPauseOrDispose {}
    }
    return access
}

fun Context.openAccessibilitySettings() {
    val key = ComponentName(this, GuardService::class.java).flattenToString()
    open(
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            // Scrolls to Minwise and marks it, on systems that support it.
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) }),
    )
}

fun Context.openUsageSettings() {
    if (!open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri()))) open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
}

fun Context.openNotificationSettings() {
    open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

fun Context.openAppInfo() {
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
}

private fun Context.packageUri() = Uri.fromParts("package", packageName, null)

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Android 13 and later lock accessibility for apps that did not come from a store until the user lifts it. */
fun Context.mayBeRestricted(): Boolean =
    Build.VERSION.SDK_INT >= 33 && packageManager.getInstallSourceInfo(packageName).installingPackageName != "com.android.vending"
