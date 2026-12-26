package app.minwise.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.minwise.BuildConfig
import app.minwise.data.AppData
import app.minwise.data.Backup
import app.minwise.data.Store
import app.minwise.data.dayOf
import app.minwise.state.BackupFiles
import app.minwise.state.Outcome
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(data: AppData, onBack: () -> Unit) {
    val c = Mw.colors
    Page("Settings", onBack) {
        Column(Modifier.fillMaxWidth().clip(Mw.panel).background(c.case).padding(12.dp)) {
            Engraving(onFace = true)
            Text("Daily goal", Modifier.padding(top = 4.dp), style = Type.title, color = c.faceInk)
            Note("The most time you want these apps to take in a day. It closes nothing by itself.", Modifier.padding(bottom = 8.dp), c.faceMuted)
            TapePull(data.goalMin, { goal -> Store.update { it.copy(goalMin = goal) } }, 5..240, "Daily goal", onFace = true)
        }

        Heading("Access")
        AccessList(rememberAccess())

        BackupSection()

        Heading("About")
        Text("Minwise ${BuildConfig.VERSION_NAME}", style = Type.body, color = Mw.colors.text)
        Note(
            "Your data stays on this phone, unless you let an AI answer. Minwise is free software under the GPL 3. " +
                "The code is at github.com/Anshuman115/minwise. The typeface is Archivo (OFL), the icons are Lucide (ISC).",
        )
    }
}

/** The three permissions, each with what it is for and the way to turn it on. */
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
        Divide()
        AccessRow(Icons.Chart, "Usage access", "Optional. Counts minutes from before Minwise and while it was off.", access.usage) {
            context.openUsageSettings()
        }
        Divide()
        AccessRow(Icons.Bell, "Notifications", "Optional. Tells you when a break or a session ends.", access.notes) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else context.openNotificationSettings()
        }
    }
    if (!access.service && context.mayBeRestricted()) {
        Column(Modifier.padding(top = 16.dp)) {
            Text("If the switch for Minwise is grey", style = Type.strong, color = Mw.colors.text)
            Note(
                "Android locks accessibility for apps installed from a file. Try the switch once, then open App info, " +
                    "tap the menu at the top right and choose \"Allow restricted settings\".",
                Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            LineButton("App info", { context.openAppInfo() })
        }
    }
}

@Composable
private fun AccessRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, about: String, on: Boolean, needed: Boolean = false, onFix: () -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.padding(top = 2.dp).size(20.dp), tint = if (!on && needed) c.stop else c.muted)
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = Type.strong, color = c.text)
                if (on) {
                    Icon(Icons.Check, null, Modifier.size(16.dp), tint = c.muted)
                    Text("On", style = Type.label, color = c.muted)
                }
            }
            Note(about)
            if (!on) {
                val space = Modifier.padding(top = 10.dp)
                if (needed) MainButton("Turn on", onFix, space) else LineButton("Turn on", onFix, space)
            }
        }
    }
}

@Composable
private fun BackupSection() {
    val c = Mw.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<Outcome?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { to ->
        if (to != null) scope.launch { said = BackupFiles.export(context, to) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from ->
        if (from != null) scope.launch { said = BackupFiles.import(context, from) }
    }
    Heading("Backup")
    Note(
        "Holds your rules, presets, goal and Gatekeeper, not your AI key or your history. The Chrome extension reads the goal and the Gatekeeper from it. " +
            "An import replaces what is here.",
        Modifier.padding(bottom = 12.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LineButton("Export", { export.launch("minwise-${dayOf(System.currentTimeMillis())}.json") }, icon = Icons.Export)
        // Some file apps do not know the type of .json files, so every file can be picked and the content decides.
        LineButton("Import", { import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, icon = Icons.Import)
    }
    said?.let { (_, text) ->
        Text(
            text, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = Type.body, color = c.text,
        )
    }
}
