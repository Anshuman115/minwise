package app.minwise.keeper

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import app.minwise.data.AppData
import app.minwise.data.Apps
import app.minwise.data.Gatekeeper
import app.minwise.data.span
import app.minwise.data.targets
import app.minwise.engine.Ai
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Level
import app.minwise.engine.Limits
import app.minwise.gate.Bubble
import app.minwise.kit.ActionState
import app.minwise.kit.Divide
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Heading
import app.minwise.kit.IconSize
import app.minwise.kit.Icons
import app.minwise.kit.LineSlider
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.QuietButton
import app.minwise.kit.Slide
import app.minwise.kit.Space
import app.minwise.kit.SwitchRow
import app.minwise.kit.TapIcon
import app.minwise.kit.TopLine
import app.minwise.kit.Type
import app.minwise.kit.gateCard

@Composable
fun KeeperScreen(data: AppData, onSettings: () -> Unit) {
    val c = Mw.colors
    val k = data.keeper
    val gatekeeper = Gatekeeper.keeper
    val level = gatekeeper.level(k.level)
    Page(header = { TopLine("Gatekeeper") { TapIcon(Icons.Settings, "Settings", onSettings) } }) {
        AiSection(k)
        // The sample stays below the slider: its height changes with the level, and would move the slider away under a finger.
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
            Text("Strictness", Modifier.weight(1f).semantics { heading() }, style = Type.row, color = c.text)
            Text(level.name, Modifier.clearAndSetSemantics {}, style = Type.row, color = c.text)
        }
        Strictness(level.level, gatekeeper.levels)
        Note(
            "How good a reason the AI wants, and how it talks. You can argue with a no. " +
                "${Limits.NOES} noes within ${Limits.NOES_WITHIN_MIN} min pause the chat for ${span(level.pauseMin)}.",
            Modifier.padding(vertical = Space.md), color = c.text,
        )
        Sample(level, data.targets.firstOrNull())
        Spacer(Modifier.height(Space.xl))
        StoredField(k.name, "Name", keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done)) {
            v -> KeeperEdits.change { it.copy(name = v) }
        }

        Heading("Your goals")
        StoredField(
            k.goals, "What you want the time for", placeholder = "Finish the thesis. Sleep by eleven.", single = false,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        ) { v -> KeeperEdits.change { it.copy(goals = v) } }
        Note("The AI reads this when it decides.", Modifier.padding(top = Space.sm))

        Notes(k.memory)
    }
}

/** How [level] would answer, on the card of the Gate. */
@Composable
private fun Sample(level: Level, target: String?) {
    val context = LocalContext.current
    val app = remember(target) { target?.let { Apps.name(context, it) } ?: "Instagram" }
    Column(
        Modifier.fillMaxWidth().gateCard()
            .padding(Space.lg).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(Space.sm),
    ) { Gatekeeper.keeper.sample(level, app).forEach { Bubble(it) } }
}

/** A slider with a stop for each of [levels], and their names under it. A name can be pressed too. Keys and screen readers use the slider. */
@Composable
private fun Strictness(chosen: Int, levels: List<Level>) {
    val c = Mw.colors
    fun choose(level: Int) = KeeperEdits.change { it.copy(level = level) }
    val slide = Slide(
        chosen, levels.first().level..levels.last().level, "Strictness", from = levels.first().level,
        state = { at -> levels.first { it.level == at }.name }, onValue = ::choose,
    )
    LineSlider(slide, Modifier.padding(top = Space.sm))
    Box(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        levels.forEachIndexed { i, level ->
            Text(
                level.name,
                Modifier.align(BiasAlignment(2f * i / levels.lastIndex - 1, 0f))
                    .focusProperties { canFocus = false }.clickable(role = Role.Button) { choose(level.level) }.padding(vertical = Space.xs),
                style = Type.label, color = if (level.level == chosen) c.text else c.muted,
            )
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
        Note("Lasting facts, such as \"night shifts on Fridays\". You can add them, and a connected AI can too.", Modifier.padding(bottom = Space.md))
    }
    if (notes.isNotEmpty()) Panel { notes.forEachIndexed { i, note ->
        if (i > 0) Divide(Space.lg)
        Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(note, Modifier.weight(1f).padding(vertical = Space.lg), style = Type.body, color = Mw.colors.text)
            TapIcon(Icons.Edit, "Edit note", {
                text = note
                editing = i
            }, tint = Mw.colors.muted)
            TapIcon(Icons.Trash, "Delete note", {
                editing = null
                KeeperEdits.deleteNote(note)
            }, tint = Mw.colors.muted)
        }
    } }
    if (editing == null) {
        GlassButton("Add a note", {
            text = ""
            editing = notes.size
        }, Modifier.padding(top = Space.sm), icon = Icons.Plus)
    } else {
        Field(text, { text = it.take(Limits.NOTE_LENGTH) }, "Note", Modifier.padding(top = Space.sm), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
        Row(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm)) {
            GlassButton("Save note", ::save)
            QuietButton("Cancel", { editing = null })
        }
    }
}

/** It comes first, because it decides what the rest of the page is for. Once set up, the form is one line on the next visit. */
@Composable
private fun AiSection(k: KeeperConfig) = Column(Modifier.padding(bottom = Space.xl)) {
    // A test that failed or still runs is shown again after a look at another page.
    var editing by remember { mutableStateOf(!k.canTest() || testAi.state is ActionState.Pending || testAi.state is ActionState.Failed) }
    Panel {
        SwitchRow(
            "Let an AI decide", k.aiOn, { on -> KeeperEdits.change { it.copy(aiOn = on) } },
            about = if (k.aiOn) "It asks what you need, and only its answer opens something that is closed." else "Off. You hold a button to open an app. Nothing is sent.",
        )
        if (k.aiOn && !editing) {
            Divide(Space.lg)
            Row(Modifier.fillMaxWidth().padding(start = Space.lg), verticalAlignment = Alignment.CenterVertically) {
                Text(k.ai.model, Modifier.weight(1f), style = Type.body, color = Mw.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                QuietButton("Change", { editing = true })
            }
        }
    }
    if (k.aiOn && editing) AiForm(k)
}

@Composable
private fun AiForm(k: KeeperConfig) {
    val c = Mw.colors
    fun set(ai: Ai) {
        testAi.reset()
        KeeperEdits.change { it.copy(ai = ai) }
    }

    Note(
        "Each time you ask, Minwise sends what you write, the app's name, the time, your passes today, your goals, your notes and a random ID for the chat to the address below. " +
            "Nothing else leaves the phone. Without an answer, nothing opens.",
        Modifier.padding(vertical = Space.lg), color = c.text,
    )
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        StoredField(k.ai.url, "Address", "https://api.example.com/v1", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Next)) {
            set(k.ai.copy(url = it))
        }
        if (k.isUnencrypted()) {
            Note("This address is not encrypted. Use it only for a computer on your own network.", color = c.text)
        }
        StoredField(k.ai.model, "Model", keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next)) { set(k.ai.copy(model = it)) }
        StoredField(k.ai.key, "Key", keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), secret = true) {
            set(k.ai.copy(key = it))
        }
    }
    testAi.EndsWithScreen()
    val state = testAi.state
    val slow = state is ActionState.Pending && state.slow
    GlassButton(if (slow) "Asking the model" else "Test connection", { testAi.run(k) }, Modifier.padding(top = Space.lg), enabled = k.canTest(), busy = slow)
    // An import can have changed the address since.
    val said = when (state) {
        is ActionState.Success -> "It answered: \"${state.value}\"".takeIf { testAi.input?.ai == k.ai }
        is ActionState.Failed -> state.why
        else -> null
    }
    if (said != null) {
        val ok = state is ActionState.Success
        val ink = if (ok) c.text else c.stop
        // It can appear below the screen's edge.
        val view = remember { BringIntoViewRequester() }
        LaunchedEffect(said) { view.bringIntoView() }
        Panel(
            Modifier.bringIntoViewRequester(view).padding(top = Space.md).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (ok) c.tile else c.stopGround,
        ) {
            Row(Modifier.padding(Space.lg), Arrangement.spacedBy(Space.md)) {
                Icon(if (ok) Icons.Check else Icons.Close, null, Modifier.size(IconSize.md), tint = ink)
                Column(Modifier.weight(1f)) {
                    Text(if (ok) "Connected" else "Not connected", style = Type.row, color = ink)
                    Text(said, style = Type.body, color = c.text)
                }
            }
        }
    }
}
