package app.minwise.keeper

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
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
import app.minwise.engine.Keeper
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Level
import app.minwise.engine.Limits
import app.minwise.engine.usesAi
import app.minwise.gate.Bubble
import app.minwise.kit.ActionState
import app.minwise.kit.Dim
import app.minwise.kit.Divide
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Heading
import app.minwise.kit.IconSize
import app.minwise.kit.Icons
import app.minwise.kit.LineSlider
import app.minwise.kit.More
import app.minwise.kit.Mw
import app.minwise.kit.MwDialog
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.PickField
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
        Note("${Limits.NOES} noes within ${Limits.NOES_WITHIN_MIN} min pause the chat for ${span(level.pauseMin)}.", Modifier.padding(vertical = Space.md))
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
            about = when {
                k.usesAi -> "It asks what you need, and only its answer opens something that is closed."
                k.aiOn -> "Choose a model to start. Until then you hold a button to open an app."
                else -> "Off. You hold a button to open an app. Nothing is sent."
            },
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
    var choosing by rememberSaveable { mutableStateOf(false) }
    /** For a service that does not list its models. */
    var typing by rememberSaveable { mutableStateOf(false) }
    fun set(ai: Ai) {
        testAi.reset()
        KeeperEdits.change { it.copy(ai = ai) }
    }
    /** Another address or key has other models. */
    fun setSource(ai: Ai) {
        getModels.reset()
        choosing = false
        set(ai)
    }
    testAi.EndsWithScreen()
    getModels.EndsWithScreen()
    val source = k.ai.copy(model = "")
    val list = getModels.state
    // An import can have changed the address since.
    val models = (list as? ActionState.Success)?.value?.takeIf { getModels.input == source }

    Column(Modifier.padding(top = Space.lg), Arrangement.spacedBy(Space.lg)) {
        StoredField(k.ai.url, "Address", "https://api.example.com/v1", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Next)) {
            setSource(Ai(it, key = k.ai.key))
        }
        if (k.isUnencrypted()) {
            Note("This address is not encrypted. Use it only for a computer on your own network.", color = Mw.colors.text)
        }
        StoredField(k.ai.key, "Key", "Leave empty if not needed", keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done), secret = true) {
            setSource(k.ai.copy(key = it))
        }
        if (typing) {
            StoredField(k.ai.model, "Model", keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done)) { set(k.ai.copy(model = it)) }
        } else {
            val slow = list is ActionState.Pending && list.slow
            PickField("Model", if (slow) "" else k.ai.model, if (slow) "Getting the models" else "Choose a model", {
                choosing = true
                if (models == null) getModels.run(source)
            }, enabled = k.ai.url.isNotBlank(), busy = slow)
        }
    }
    if (choosing && models != null) {
        ModelDialog(models, k.ai.model, { choosing = false }) { model ->
            choosing = false
            val ai = k.ai.copy(model = model)
            set(ai)
            testAi.run(k.copy(ai = ai))
        }
    }
    if (list is ActionState.Failed && !typing) Outcome(ok = false, list.why) {
        // In line with the words above it.
        QuietButton("Type a model name", { typing = true }, Modifier.padding(start = IconSize.md + Space.md), color = Mw.colors.text)
    }

    val state = testAi.state
    val slow = state is ActionState.Pending && state.slow
    if (k.canTest()) {
        GlassButton(if (slow) "Asking the model" else "Test connection", { testAi.run(k) }, Modifier.padding(top = Space.lg), busy = slow)
    }
    when (state) {
        is ActionState.Success -> if (testAi.input?.ai == k.ai) Outcome(ok = true, "It answered: \"${state.value}\"")
        is ActionState.Failed -> Outcome(ok = false, state.why)
        else -> {}
    }
    More(
        "How this works",
        "Any service with an OpenAI style address works. Each time you ask, Minwise sends what you write, the app's name, the time, your passes today, your goals, " +
            "your notes and a random ID for the chat to that address. Nothing else leaves the phone. Without an answer, nothing opens.",
        Modifier.padding(top = Space.md),
    )
}

/** How a connection went, and what can be done about it. */
@Composable
private fun Outcome(ok: Boolean, said: String, more: @Composable () -> Unit = {}) {
    val c = Mw.colors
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
        more()
    }
}

/** A list longer than this can be searched. */
private const val SHORT_LIST = 8

@Composable
private fun ModelDialog(models: List<String>, chosen: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(models, query) { Keeper.matching(models, query) }
    val long = models.size > SHORT_LIST
    MwDialog("Choose a model", onDismiss, buttons = { QuietButton("Cancel", onDismiss) }) {
        if (long) Field(query, { query = it }, "Search models", Modifier.padding(bottom = Space.sm),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search), inlineLabel = true)
        LazyColumn(
            Modifier.fillMaxWidth().then(if (long) Modifier.height(Dim.chat) else Modifier.heightIn(max = Dim.chat)),
            rememberLazyListState(models.indexOf(chosen).coerceAtLeast(0)),
        ) {
            if (shown.isEmpty()) item { Note("No model is called \"${query.trim()}\".", Modifier.padding(vertical = Space.lg)) }
            items(shown, { it }) { model -> ModelRow(model, model == chosen) { onPick(model) } }
        }
    }
}

/** A name such as "openai/gpt-6" stands on two lines, or the longer ones break in the middle of a word. */
@Composable
private fun ModelRow(model: String, chosen: Boolean, onPick: () -> Unit) {
    val c = Mw.colors
    val maker = model.substringBeforeLast('/', "")
    Column(
        Modifier.fillMaxWidth().clip(Mw.inner).background(if (chosen) c.fill else Color.Transparent)
            .selectable(chosen, role = Role.RadioButton, onClick = onPick)
            .heightIn(min = Dim.main).padding(horizontal = Space.md, vertical = Space.sm),
        Arrangement.Center,
    ) {
        Text(model.substringAfterLast('/'), style = Type.body, color = if (chosen) c.onFill else c.text)
        if (maker.isNotEmpty()) Text(maker, style = Type.small, color = if (chosen) c.onFill else c.muted)
    }
}
