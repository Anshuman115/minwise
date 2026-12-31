package app.minwise.access

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import app.minwise.guard.GuardService
import app.minwise.guard.Sessions
import app.minwise.guard.Usage
import app.minwise.kit.Divide
import app.minwise.kit.GlassButton
import app.minwise.kit.IconSize
import app.minwise.kit.Icons
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Panel
import app.minwise.kit.Space
import app.minwise.kit.Type
import app.minwise.kit.launching

data class Access(val service: Boolean, val usage: Boolean, val notes: Boolean)

private fun readAccess(context: Context) =
    Access(serviceOn(context), Usage.hasAccess(context), Sessions.mayNotify(context))

private fun serviceOn(context: Context): Boolean {
    val mine = ComponentName(context, GuardService::class.java)
    val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    return on.split(':').any { ComponentName.unflattenFromString(it) == mine }
}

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

private fun Context.openUsageSettings() {
    // Not every phone has a page for one app alone.
    if (!launching(null) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri())) }) open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
}

private fun Context.openNotificationSettings() {
    open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

private fun Context.openAppInfo() {
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
}

private fun Context.packageUri() = Uri.fromParts("package", packageName, null)

private fun Context.open(intent: Intent) = launching("This page could not be opened. Look for Minwise in the Settings of your phone.") { startActivity(intent) }

/** Android 13 and later lock accessibility for apps that did not come from a store until the user lifts it. */
private fun Context.mayBeRestricted(): Boolean =
    Build.VERSION.SDK_INT >= 33 && packageManager.getInstallSourceInfo(packageName).installingPackageName != "com.android.vending"

@Composable
fun ServiceOff(modifier: Modifier = Modifier, onFix: () -> Unit) {
    val c = Mw.colors
    Column(modifier.fillMaxWidth().clip(Mw.control).background(c.stopGround).padding(Space.lg)) {
        Text("Minwise is off", style = Type.row, color = c.text)
        Text("Nothing is closed until you turn on its accessibility access.", style = Type.small, color = c.text)
        MainButton("Turn on", dropUnlessResumed(block = onFix), Modifier.padding(top = Space.lg))
    }
}

@Composable
fun AccessList(access: Access) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.openNotificationSettings()
    }
    Panel {
        AccessRow(Icons.Eye, "Accessibility", "Sees which app is in front and where its feed is, to close it.", access.service, needed = true) {
            context.openAccessibilitySettings()
        }
        Divide(ICON_TEXT)
        AccessRow(Icons.Chart, "Usage access", "Optional. Counts minutes from before Minwise and while it was off.", access.usage) {
            context.openUsageSettings()
        }
        Divide(ICON_TEXT)
        AccessRow(Icons.Bell, "Notifications", "Optional. Tells you when a break or a session ends.", access.notes) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else context.openNotificationSettings()
        }
    }
    if (!access.service && context.mayBeRestricted()) {
        Column(Modifier.padding(horizontal = Space.sm, vertical = Space.lg)) {
            Text("If the switch for Minwise is grey", style = Type.row, color = Mw.colors.text)
            Note(
                "Android locks accessibility for apps installed from a file. Try the switch once, then open App info, " +
                    "tap the menu at the top right and choose \"Allow restricted settings\".",
                Modifier.padding(top = Space.xxs, bottom = Space.md),
            )
            GlassButton("App info", dropUnlessResumed { context.openAppInfo() })
        }
    }
}

/** Where the words of a row start, past its icon. */
private val ICON_TEXT = Space.lg + IconSize.md + Space.lg

@Composable
private fun AccessRow(icon: ImageVector, title: String, about: String, on: Boolean, needed: Boolean = false, onFix: () -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().padding(Space.lg), Arrangement.spacedBy(Space.lg)) {
        Icon(icon, null, Modifier.padding(top = Space.xxs).size(IconSize.md), tint = if (!on && needed) c.stop else c.muted)
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = Type.row, color = c.text)
                if (on) {
                    Icon(Icons.Check, null, Modifier.size(IconSize.sm), tint = c.muted)
                    Text("On", style = Type.label, color = c.muted)
                }
            }
            Note(about)
            if (!on) {
                val space = Modifier.padding(top = Space.md)
                val fix = dropUnlessResumed(block = onFix)
                if (needed) MainButton("Turn on", fix, space) else GlassButton("Turn on", fix, space)
            }
        }
    }
}
