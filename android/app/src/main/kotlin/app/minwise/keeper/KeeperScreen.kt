package app.minwise.keeper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.minwise.data.AppData
import app.minwise.data.Gatekeeper
import app.minwise.data.span
import app.minwise.engine.Ai
import app.minwise.engine.KeeperConfig
import app.minwise.engine.LEVELS
import app.minwise.engine.NOTE_LENGTH
import app.minwise.kit.Divide
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.Light
import app.minwise.kit.LineSlider
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.QuietButton
import app.minwise.kit.SkyBox
import app.minwise.kit.SkyTitle
import app.minwise.kit.Slide
import app.minwise.kit.SwitchRow
import app.minwise.kit.TapIcon
import app.minwise.kit.Type
import kotlinx.coroutines.launch

/** How much light each strictness leaves, from Easy to Strict. */
private val Lights = floatArrayOf(.95f, .7f, .46f, .24f, .06f)

@Composable
fun KeeperScreen(data: AppData, onSettings: () -> Unit) {
    val c = Mw.colors
    val k = data.keeper
    val gatekeeper = Gatekeeper.keeper
    val level = gatekeeper.level(k.level)
    Page(header = {
        SkyBox(Light(.5f, Lights[level.level - 1])) {
            SkyTitle("Keeper", onSettings)
            Text(
                gatekeeper.greeting(k, "Instagram"),
                Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = 32.dp, top = 22.dp, end = 32.dp).heightIn(min = 105.dp),
                style = Type.greeting, color = c.text, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(88.dp))
        }
    }) {
        Spacer(Modifier.height(64.dp))
        val says = "${level.name}. “${level.says}”"
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text("How strict", Modifier.weight(1f).semantics { heading() }, style = Type.title, color = c.text)
            Text(says, style = Type.body, color = c.text)
        }
        LineSlider(
            Slide(level.level, LEVELS, "How strict", from = LEVELS.first, state = { says }) { next ->
                KeeperEdits.change { it.copy(level = next) }
            },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Note(gatekeeper.levels.first().name)
            Note(gatekeeper.levels.last().name)
        }
        Note(
            "How good a reason the AI wants. You can argue with a no. Three within 10 min pause the chat for ${span(level.pauseMin)}.",
            Modifier.padding(top = 12.dp),
        )

        Voices(k)
        Text(
            "With an AI connected, the Gatekeeper asks what you need and only its answer opens something that is closed. Without one, you hold a button to open it.",
            Modifier.padding(top = 24.dp, bottom = 16.dp), style = Type.body, color = c.text,
        )
        StoredField(k.name, "Name", keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done)) {
            v -> KeeperEdits.change { it.copy(name = v) }
        }

        Heading("Your goals")
        StoredField(
            k.goals, "What you want the time for", placeholder = "Finish the thesis. Sleep by eleven.", single = false,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        ) { v -> KeeperEdits.change { it.copy(goals = v) } }
        Note("The AI reads this when it decides.", Modifier.padding(top = 8.dp))

        Notes(k.memory)
        AiSection(k)
    }
}

/** The voices as plain buttons, four in a row, two where large text needs the room. */
@Composable
private fun Voices(config: KeeperConfig) {
    val c = Mw.colors
    val voices = Gatekeeper.keeper.personas
    val chosen = Gatekeeper.keeper.persona(config.persona)
    Row(Modifier.fillMaxWidth().padding(top = 32.dp), Arrangement.spacedBy(12.dp)) {
        Text("Voice", Modifier.weight(1f).semantics { heading() }, style = Type.title, color = c.text)
        Note(chosen.about)
    }
    val across = if (LocalDensity.current.fontScale > 1.3f) 2 else 4
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(), Arrangement.spacedBy(6.dp)) {
        voices.chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                row.forEach { voice ->
                    val on = voice.id == chosen.id
                    Box(
                        Modifier.weight(1f).clip(Mw.control).background(if (on) c.fill else c.glass)
                            .selectable(on, role = Role.RadioButton) { KeeperEdits.change { it.copy(persona = voice.id) } }
                            .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 10.dp),
                        Alignment.Center,
                    ) { Text(voice.name, style = Type.small, color = if (on) c.onFill else c.text, textAlign = TextAlign.Center) }
                }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StoredField(
    value: String,
    label: String,
    placeholder: String? = null,
    single: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    secret: Boolean = false,
    onChange: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(value) }
    // An import can change the stored value from outside.
    var last by rememberSaveable { mutableStateOf(value) }
    if (value != last) {
        if (value != text) text = value
        last = value
    }
    Field(
        text,
        {
            text = it
            onChange(it)
        },
        label, placeholder = placeholder, single = single, keyboard = keyboard,
        transform = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
private fun Notes(notes: List<String>) {
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    fun save() {
        editing?.let { KeeperEdits.setNote(it, text) }
        editing = null
    }

    Heading("Notes it keeps")
    if (notes.isEmpty() && editing == null) {
        Note("Lasting facts, such as \"night shifts on Fridays\". You can add them, and a connected AI can too.", Modifier.padding(bottom = 12.dp))
    }
    notes.forEachIndexed { i, note ->
        if (i > 0) Divide()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(note, Modifier.weight(1f).padding(vertical = 14.dp), style = Type.body, color = Mw.colors.text)
            TapIcon(Icons.Edit, "Edit note", {
                text = note
                editing = i
            }, tint = Mw.colors.muted)
            TapIcon(Icons.Trash, "Delete note", {
                editing = null
                KeeperEdits.deleteNote(note)
            }, tint = Mw.colors.muted)
        }
    }
    if (editing == null) {
        GlassButton("Add a note", {
            text = ""
            editing = notes.size
        }, Modifier.padding(top = 8.dp), icon = Icons.Plus)
    } else {
        Field(text, { text = it.take(NOTE_LENGTH) }, "Note", Modifier.padding(top = 8.dp), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            GlassButton("Save note", ::save)
            QuietButton("Cancel", { editing = null })
        }
    }
}

@Composable
private fun AiSection(k: KeeperConfig) {
    val c = Mw.colors
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Tested?>(null) }
    fun set(ai: Ai) {
        result = null
        KeeperEdits.change { it.copy(ai = ai) }
    }

    Heading("Connect an AI")
    Panel {
        SwitchRow(
            "Let an AI decide", k.aiOn, { on -> KeeperEdits.change { it.copy(aiOn = on) } },
            about = "Off, you hold a button to open an app. Nothing is sent.",
        )
    }
    if (!k.aiOn) return
    Note(
        "Each time you ask, Minwise sends what you write, the app's name, the time, your passes today, your goals, your notes and a random ID for the chat to the address below. " +
            "Nothing else leaves the phone. Without an answer, nothing opens.",
        Modifier.padding(vertical = 16.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StoredField(k.ai.url, "Address", "https://api.example.com/v1", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)) {
            set(k.ai.copy(url = it))
        }
        if (k.isUnencrypted()) {
            Note("This address is not encrypted. Use it only for a computer on your own network.", color = c.text)
        }
        StoredField(k.ai.model, "Model", keyboard = KeyboardOptions(autoCorrectEnabled = false)) { set(k.ai.copy(model = it)) }
        StoredField(k.ai.key, "Key", keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), secret = true) {
            set(k.ai.copy(key = it))
        }
    }
    GlassButton(if (busy) "Asking the model" else "Test connection", {
        busy = true
        result = null
        scope.launch {
            result = testAi(k)
            busy = false
        }
    }, Modifier.padding(top = 16.dp), enabled = k.canTest(), busy = busy)
    result?.let {
        val ink = if (it.ok) c.text else c.stop
        // The button sits at the end of a long page, so its answer would land below the screen.
        val view = remember { BringIntoViewRequester() }
        LaunchedEffect(it) { view.bringIntoView() }
        Panel(
            Modifier.bringIntoViewRequester(view).padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (it.ok) c.glass else c.stopGround,
        ) {
            Row(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
                Icon(if (it.ok) Icons.Check else Icons.Close, null, Modifier.size(20.dp), tint = ink)
                Column(Modifier.weight(1f)) {
                    Text(if (it.ok) "Connected" else "Not connected", style = Type.row, color = ink)
                    Text(it.said, style = Type.body, color = c.text)
                }
            }
        }
    }
}
