package app.minwise.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.minwise.data.AppInfo
import app.minwise.data.Apps
import app.minwise.data.FEED_APPS

/** Search and tick apps. The common feeds that are installed come first. */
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
        val c = Mw.colors
        Text(
            title,
            Modifier.fillMaxWidth().background(c.case).padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
            style = Type.label, color = c.faceInk,
        )
    }
    items(apps, { it.id }) { app ->
        val c = Mw.colors
        val on = app.id in picked
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { toggle(app.id) }
                .heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(42.dp).drawWithCache {
                val notch = 6.dp.toPx()
                val corners = Path().apply {
                    for (x in listOf(0f, size.width)) for (y in listOf(0f, size.height)) {
                        moveTo(x, y + if (y == 0f) notch else -notch)
                        lineTo(x, y)
                        lineTo(x + if (x == 0f) notch else -notch, y)
                    }
                }
                onDrawBehind { drawPath(corners, if (on) c.text else c.line, style = Stroke(1.dp.toPx())) }
            }, Alignment.Center) { AppIcon(app.id, 32.dp) }
            Column(Modifier.weight(1f)) {
                Text(app.name, style = Type.strong, color = c.text)
                if (app.id in FEED_APPS) Note("Can close only the feeds")
            }
            Tick(on)
        }
        Divide(0.dp)
    }
}
