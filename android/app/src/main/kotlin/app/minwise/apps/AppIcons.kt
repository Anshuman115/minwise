package app.minwise.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.minwise.data.Apps
import app.minwise.kit.Icons
import app.minwise.kit.Mw
import app.minwise.kit.Type

@Composable
fun AppIcon(id: String, size: Dp) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 48.dp.roundToPx() }
    // Keyed, or a tile that changes places would keep the icon of the app before.
    val icon by key(id) { produceState(Apps.cachedIcon(id)) { if (value == null) value = Apps.icon(context, id, px) } }
    val shown = icon
    if (shown != null) Image(shown, null, Modifier.size(size))
    else Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Mw.colors.glass))
}

@Composable
fun AppIcons(ids: List<String>, size: Dp, max: Int = 5) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val shown = if (ids.size > max) ids.take(max - 1) else ids
        shown.forEach { AppIcon(it, size) }
        if (ids.size > shown.size) Text("+${ids.size - shown.size}", style = Type.small, color = Mw.colors.muted)
    }
}

@Composable
fun rememberAppName(id: String): String {
    val context = LocalContext.current
    return remember(id) { Apps.name(context, id) }
}

@Composable
fun AppsRow(ids: List<String>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, ripple(), role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ids.isEmpty()) {
            Text("Choose apps", Modifier.weight(1f), style = Type.row, color = Mw.colors.text)
        } else {
            Box(Modifier.weight(1f)) { AppIcons(ids, 32.dp, 6) }
            Text("Change", style = Type.label, color = Mw.colors.muted)
        }
        Icon(Icons.Next, null, Modifier.padding(start = 8.dp).size(20.dp), tint = Mw.colors.muted)
    }
}
