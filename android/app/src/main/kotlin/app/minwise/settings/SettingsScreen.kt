package app.minwise.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.minwise.BuildConfig
import app.minwise.access.AccessList
import app.minwise.access.rememberAccess
import app.minwise.data.AppData
import app.minwise.data.Store
import app.minwise.data.dayOf
import app.minwise.kit.Engraving
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.LineButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.TapePull
import app.minwise.kit.Type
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

@Composable
private fun BackupSection() {
    val c = Mw.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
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
    said?.let {
        Text(
            it, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = Type.body, color = c.text,
        )
    }
}
