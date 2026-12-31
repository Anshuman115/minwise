package app.minwise.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.dropUnlessResumed
import app.minwise.BuildConfig
import app.minwise.access.AccessList
import app.minwise.access.rememberAccess
import app.minwise.data.AppData
import app.minwise.data.Store
import app.minwise.data.dayOf
import app.minwise.data.span
import app.minwise.engine.Keeper
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Limits
import app.minwise.engine.holdFirst
import app.minwise.engine.holdMore
import app.minwise.kit.ActionState
import app.minwise.kit.GlassButton
import app.minwise.kit.Head
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.LineSlider
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Slide
import app.minwise.kit.Space
import app.minwise.kit.Tile
import app.minwise.kit.Type
import app.minwise.kit.launching
import app.minwise.kit.minutesSlide

@Composable
fun SettingsScreen(data: AppData, onBack: () -> Unit) {
    val c = Mw.colors
    Page(header = { Head("Settings", onBack) }) {
        Heading("Daily goal", first = true)
        Tile {
            Text(span(data.goalMin), style = Type.word, color = c.text)
            Note("The most time you want these apps to take in a day. It closes nothing by itself.", color = c.dim)
            LineSlider(
                minutesSlide(data.goalMin, Limits.GOAL_FROM..Limits.GOAL_TO, "Daily goal") { goal -> Store.update { it.copy(goalMin = goal) } },
                Modifier.padding(top = Space.sm),
            )
        }

        HoldToOpenSection(data.keeper)

        Heading("Access")
        AccessList(rememberAccess())

        BackupSection()

        Heading("About")
        Text("Minwise ${BuildConfig.VERSION_NAME}", style = Type.body, color = Mw.colors.text)
        Note(
            "Your data stays on this phone, unless you let an AI answer. Minwise is free software under the GPL 3. " +
                "The code is at github.com/Anshuman115/minwise. The typeface is Bricolage Grotesque (OFL), the icons are Lucide (ISC), the photographs are from Unsplash.",
        )
    }
}

@Composable
private fun HoldToOpenSection(keeper: KeeperConfig) {
    Heading("Hold to open")
    Tile {
        Note("Used when no AI decides.", color = Mw.colors.dim)
        HoldTime("First minute", keeper.holdFirst, Limits.HOLD_FIRST_FROM..Limits.HOLD_FIRST_TO) { seconds ->
            Store.update { it.copy(keeper = it.keeper.copy(holdFirstSeconds = seconds)) }
        }
        HoldTime("Each further minute", keeper.holdMore, Limits.HOLD_MORE_FROM..Limits.HOLD_MORE_TO) { seconds ->
            Store.update { it.copy(keeper = it.keeper.copy(holdMoreSeconds = seconds)) }
        }
        Note(Keeper.holdSays(keeper.holdFirst, keeper.holdMore), Modifier.padding(top = Space.sm), color = Mw.colors.dim)
    }
}

@Composable
private fun HoldTime(label: String, value: Int, range: IntRange, onValue: (Int) -> Unit) {
    Text("$label: $value s", Modifier.padding(top = Space.md), style = Type.row, color = Mw.colors.text)
    LineSlider(
        Slide(value, range, "Seconds for ${label.lowercase()}", from = range.first, step = { Limits.HOLD_STEP }, state = { "$it seconds" }, onValue = onValue),
    )
}

@Composable
private fun BackupSection() {
    val c = Mw.colors
    val context = LocalContext.current
    val files = context.applicationContext.contentResolver
    BackupFiles.transfer.EndsWithScreen()
    val state = BackupFiles.transfer.state
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { to ->
        if (to != null) BackupFiles.export(files, to)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from ->
        if (from != null) BackupFiles.import(files, from)
    }
    val noFiles = "This phone has no app for choosing a file."
    Heading("Backup")
    Note(
        "Holds your rules, presets, goal and Gatekeeper, not your AI key or your history. The Chrome extension reads the goal and the Gatekeeper from it. " +
            "An import replaces what is here.",
        Modifier.padding(bottom = Space.md),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        val busy = state is ActionState.Pending && state.slow
        GlassButton("Export", dropUnlessResumed {
            context.launching(noFiles) { export.launch("minwise-${dayOf(System.currentTimeMillis())}.json") }
        }, icon = Icons.Export, busy = busy)
        // Some file apps do not know the type of .json files, so every file can be picked and the content decides.
        GlassButton("Import", dropUnlessResumed {
            context.launching(noFiles) { import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
        }, icon = Icons.Import, busy = busy)
    }
    val said = when (state) {
        is ActionState.Success -> state.value
        is ActionState.Failed -> state.why
        else -> null
    }
    if (said != null) Text(
        said, Modifier.padding(top = Space.md).semantics { liveRegion = LiveRegionMode.Polite },
        style = Type.body, color = if (state is ActionState.Failed) c.stop else c.text,
    )
}
