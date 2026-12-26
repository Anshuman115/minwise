package app.minwise.keeper

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import app.minwise.engine.NOTE_LENGTH
import app.minwise.kit.Case
import app.minwise.kit.Divide
import app.minwise.kit.Engraving
import app.minwise.kit.Field
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.LineButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.QuietButton
import app.minwise.kit.SwitchRow
import app.minwise.kit.TapIcon
import app.minwise.kit.TapeBar
import app.minwise.kit.Type
import app.minwise.kit.VoiceBody
import app.minwise.kit.VoiceCase
import app.minwise.kit.voiceAspect
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

@Composable
fun KeeperScreen(data: AppData, onSettings: () -> Unit) {
    val c = Mw.colors
    val k = data.keeper
    val gatekeeper = Gatekeeper.keeper
    Page("Keeper", actions = { TapIcon(Icons.Settings, "Settings", onSettings) }) {
        val chosen = gatekeeper.level(k.level)
        Column(Modifier.fillMaxWidth().clip(Mw.panel).background(c.case).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Strictness", style = Type.title, color = c.faceInk)
                    Note("up to ${chosen.maxPass} min", Modifier.padding(top = 4.dp), c.faceMuted)
                    Note("${chosen.passesPerDay} ${if (chosen.passesPerDay == 1) "pass" else "passes"} a day. A no holds for ${span(chosen.holdMin)}.", color = c.faceMuted)
                }
                Case(false, Modifier.width(72.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp).selectableGroup().drawBehind {
                    val rail = 15.dp.toPx()
                    drawLine(c.faceMuted.copy(alpha = .48f), Offset(0f, rail), Offset(size.width, rail), 1f)
                },
            ) {
                gatekeeper.levels.forEach { level ->
                    val selected = level.level == chosen.level
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton) {
                            KeeperEdits.change { it.copy(level = level.level) }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.width(if (selected) 40.dp else 26.dp).height(if (selected) 28.dp else 20.dp)
                                .padding(top = 2.dp).background(if (selected) c.faceInk else c.case, Mw.tape)
                                .drawBehind {
                                    val ink = if (selected) c.case else c.faceMuted
                                    for (i in 1..3) {
                                        val x = size.width * i / 4
                                        drawLine(ink, Offset(x, 5.dp.toPx()), Offset(x, size.height - 4.dp.toPx()), if (selected) 2.dp.toPx() else 1.dp.toPx())
                                    }
                                },
                        )
                        Text(level.name, Modifier.padding(top = 4.dp), style = Type.label, textAlign = TextAlign.Center,
                            color = if (selected) c.faceInk else c.faceMuted)
                    }
                }
            }
            Engraving(onFace = true)
        }

        Heading("Voice")
        VoiceShelf(k)
        Text(
            "The Gatekeeper answers when you open something that is closed. It lets you in for a reason and holds you back from a reflex.",
            Modifier.padding(vertical = 16.dp), style = Type.body, color = c.text,
        )
        StoredField(k.name, "Name", keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done)) {
            v -> KeeperEdits.change { it.copy(name = v) }
        }

        Heading("Your goals")
        StoredField(
            k.goals, "What you want the time for", placeholder = "Finish the thesis. Sleep by eleven.", single = false,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        ) { v -> KeeperEdits.change { it.copy(goals = v) } }
        Note("The Gatekeeper repeats this when it says no.", Modifier.padding(top = 8.dp))

        Notes(k.memory)
        AiSection(k)
    }
}

@Composable
private fun VoiceShelf(config: KeeperConfig) {
    val c = Mw.colors
    val keeper = Gatekeeper.keeper
    val voices = keeper.personas
    val initial = voices.indexOfFirst { it.id == config.persona }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = initial) { voices.size }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(config.persona)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { i ->
            val voice = voices[i].id
            if (voice != current) KeeperEdits.change { it.copy(persona = voice) }
        }
    }

    Column(Modifier.fillMaxWidth().clip(Mw.panel).background(c.control)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val slot = 128.dp
            HorizontalPager(
                pager, contentPadding = PaddingValues(horizontal = ((maxWidth - slot) / 2).coerceAtLeast(0.dp)),
                pageSize = PageSize.Fixed(slot),
            ) { i ->
                val voice = voices[i]
                Box(
                    Modifier.fillMaxWidth().height(152.dp).padding(top = 8.dp)
                        .semantics { contentDescription = voice.name }
                        .clickable(role = Role.Button) { scope.launch { pager.animateScrollToPage(i) } },
                    Alignment.Center,
                ) {
                    // What is wider than the case hangs outside the slot, so every case stands in line.
                    val body = 126.dp * VoiceBody
                    val width = 126.dp * voiceAspect(voice.id)
                    VoiceCase(voice.id, Modifier.offset(x = (width - body) / 2).requiredWidth(width).graphicsLayer {
                        val distance = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                        transformOrigin = TransformOrigin(body / width / 2, .5f)
                        scaleX = 1f - .24f * distance
                        scaleY = scaleX
                        alpha = 1f - .3f * distance
                        translationY = distance * 12.dp.toPx()
                    })
                }
            }
        }
        val index = pager.settledPage
        val voice = voices[index]
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TapIcon(Icons.Back, "Previous voice", { scope.launch { pager.animateScrollToPage(index - 1) } }, enabled = index > 0)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(voice.name, style = Type.title, color = c.text, textAlign = TextAlign.Center)
                Note(voice.about)
            }
            TapIcon(Icons.Next, "Next voice", { scope.launch { pager.animateScrollToPage(index + 1) } }, enabled = index < voices.lastIndex)
        }
        Text(
            "\"${keeper.greeting(config.copy(persona = voice.id), "Instagram")}\"",
            Modifier.fillMaxWidth().background(c.case).padding(12.dp), style = Type.strong, color = c.faceInk,
        )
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
    if (notes.isNotEmpty()) {
        Panel(Modifier.padding(bottom = 12.dp)) {
            notes.forEachIndexed { i, note ->
                if (i > 0) Divide()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
        }
    }
    if (editing == null) {
        LineButton("Add a note", {
            text = ""
            editing = notes.size
        }, icon = Icons.Plus)
    } else {
        Field(text, { text = it.take(NOTE_LENGTH) }, "Note", keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            LineButton("Save note", ::save)
            QuietButton("Cancel", { editing = null })
        }
    }
}

@Composable
private fun AiSection(k: KeeperConfig) {
    val c = Mw.colors
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    fun set(ai: Ai) {
        result = null
        KeeperEdits.change { it.copy(ai = ai) }
    }

    Heading("Connect an AI")
    Panel {
        SwitchRow(
            "Let an AI answer", k.aiOn, { on -> KeeperEdits.change { it.copy(aiOn = on) } },
            about = "Off, the Gatekeeper runs on this phone and nothing is sent.",
        )
    }
    if (!k.aiOn) return
    Note(
        "Each check in sends what you write, the app's name, the time, your passes today, your goals and your notes to the address below. " +
            "Nothing else leaves the phone. Your strictness limits still hold, and without an answer the offline Gatekeeper takes over.",
        Modifier.padding(vertical = 16.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StoredField(k.ai.url, "Address", "https://api.openai.com/v1", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)) {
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
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LineButton("Test connection", {
            busy = true
            result = null
            scope.launch {
                result = testAi(k)
                busy = false
            }
        }, enabled = !busy && k.canTest())
        if (busy) TapeBar(1f, 1f, 12.dp, Modifier.width(48.dp))
    }
    result?.let {
        Text(
            it, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = Type.body, color = c.text,
        )
    }
}
