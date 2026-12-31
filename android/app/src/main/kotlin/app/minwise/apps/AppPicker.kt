package app.minwise.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.minwise.data.AppInfo
import app.minwise.data.Apps
import app.minwise.data.FeedApp
import app.minwise.kit.Divide
import app.minwise.kit.Field
import app.minwise.kit.Head
import app.minwise.kit.Icons
import app.minwise.kit.LocalBarSpace
import app.minwise.kit.LocalRailSpace
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.TapIcon
import app.minwise.kit.Tick
import app.minwise.kit.Type
import app.minwise.kit.WIDTH

@Composable
fun AppPicker(picked: List<String>, onPicked: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apps by produceState<Pair<List<AppInfo>, List<AppInfo>>?>(null) { value = Apps.launchable(context) }
    var query by rememberSaveable { mutableStateOf("") }
    val toggle = { id: String -> onPicked(if (id in picked) picked - id else picked + id) }

    Column(modifier) {
        Field(
            query, { query = it }, "Search apps", Modifier.padding(bottom = 8.dp),
            keyboard = KeyboardOptions(imeAction = ImeAction.Search), inlineLabel = true,
            trailing = {
                if (query.isEmpty()) Icon(Icons.Search, null, tint = Mw.colors.muted) else TapIcon(Icons.Close, "Clear search", { query = "" })
            },
        )
        val (common, rest) = apps ?: return@Column
        val term = query.trim()
        val first = remember(common, term) { common.filter { it.name.contains(term, ignoreCase = true) } }
        val others = remember(rest, term) { rest.filter { it.name.contains(term, ignoreCase = true) } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (first.isEmpty() && others.isEmpty()) item { Note("No app is called \"$term\".", Modifier.padding(vertical = 24.dp)) }
            group("Common feeds", first, picked, toggle)
            group("Other apps", others, picked, toggle)
        }
    }
}

private fun LazyListScope.group(title: String, apps: List<AppInfo>, picked: List<String>, toggle: (String) -> Unit) {
    if (apps.isEmpty()) return
    stickyHeader(title) {
        Text(
            title,
            Modifier.fillMaxWidth().background(Mw.colors.ground).padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
            style = Type.small, color = Mw.colors.muted,
        )
    }
    items(apps, { it.id }) { app ->
        val c = Mw.colors
        val on = app.id in picked
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { toggle(app.id) }
                .heightIn(min = 60.dp).padding(vertical = 8.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            AppIcon(app.id, 36.dp)
            Column(Modifier.weight(1f)) {
                Text(app.name, style = Type.row, color = c.text)
                if (FeedApp.of(app.id) != null) Note("Can close only the feeds")
            }
            Tick(on)
        }
        Divide()
    }
}

@Composable
fun PickerPage(picked: List<String>, onPicked: (List<String>) -> Unit, onDone: () -> Unit) {
    // Under a floating bar the button stays above it.
    val bar = LocalBarSpace.current
    val room = if (bar > 0.dp) Modifier.padding(bottom = bar) else Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    Column(
        Modifier.fillMaxSize().background(Mw.colors.ground).then(room).imePadding().padding(start = LocalRailSpace.current),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Head("Choose apps", onDone)
        AppPicker(picked, onPicked, Modifier.weight(1f).widthIn(max = WIDTH).padding(horizontal = 20.dp))
        MainButton(
            if (picked.isEmpty()) "Done" else "Done, ${picked.size} chosen", onDone,
            Modifier.widthIn(max = WIDTH).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}
