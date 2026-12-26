package app.minwise.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.minwise.data.Store
import app.minwise.data.span
import app.minwise.data.withEmergency

private val LENGTHS = listOf(30, 60, 240, 1440)

/** A quiet button that unfolds into four lengths and one confirming tap. Opens everything and ends any session. */
@Composable
fun EmergencyPass(modifier: Modifier = Modifier, onOpened: () -> Unit = {}) {
    var open by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(30) }
    if (!open) {
        QuietButton("Emergency pass", { open = true }, modifier, color = Mw.colors.muted)
        return
    }
    val c = Mw.colors
    Column(modifier.fillMaxWidth().background(c.control, Mw.control).padding(8.dp)) {
        Engraving()
        Text("Emergency pass", style = Type.title, color = c.text)
        Note("Opens every app and ends any session. No questions.", Modifier.padding(bottom = 8.dp))
        Segments(LENGTHS.map { it to span(it) }, minutes, { minutes = it })
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MainButton("Open everything for ${span(minutes)}", {
                Store.update { it.withEmergency(minutes, System.currentTimeMillis()) }
                open = false
                onOpened()
            }, Modifier.weight(1f))
            QuietButton("Cancel", { open = false })
        }
    }
}
