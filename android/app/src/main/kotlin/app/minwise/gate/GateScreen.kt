package app.minwise.gate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.minwise.MinwiseApp
import app.minwise.data.AppData
import app.minwise.data.EventKind
import app.minwise.data.Store
import app.minwise.data.countToday
import app.minwise.data.countdown
import app.minwise.data.moment
import app.minwise.data.nextCheckFor
import app.minwise.data.opening
import app.minwise.data.opensAtFor
import app.minwise.data.reason
import app.minwise.data.span
import app.minwise.data.verdictFor
import app.minwise.engine.Close
import app.minwise.engine.Verdict
import app.minwise.engine.Why
import app.minwise.engine.phaseAt
import app.minwise.ui.AppIcon
import app.minwise.ui.Case
import app.minwise.ui.Divide
import app.minwise.ui.Engraving
import app.minwise.ui.EmergencyPass
import app.minwise.ui.Field
import app.minwise.ui.Icons
import app.minwise.ui.LineButton
import app.minwise.ui.MainButton
import app.minwise.ui.Mw
import app.minwise.ui.Note
import app.minwise.ui.TapIcon
import app.minwise.ui.TapeBar
import app.minwise.ui.TapePull
import app.minwise.ui.Type
import app.minwise.ui.VoiceCase
import app.minwise.ui.rememberAppName
import app.minwise.ui.rememberNow
import kotlinx.coroutines.delay

private val QUICK = listOf("Reply to a message", "Look something up", "Just bored")

@Composable
fun GateScreen(model: GateModel, onOpen: () -> Unit, onNotNow: () -> Unit, onFocus: () -> Unit) {
    val data by Store.data.collectAsStateWithLifecycle()
    val target = model.target
    val name = rememberAppName(target)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Follows the rules: wakes at the next moment something can change, never in between.
    LaunchedEffect(data, target) {
        while (true) {
            now = System.currentTimeMillis()
            val hold = data.live.holds[target]?.minus(now)?.takeIf { it > 0 }
            delay(listOfNotNull(data.nextCheckFor(target, now), hold).minOrNull() ?: break)
        }
    }
    val verdict = data.verdictFor(target, now)
    val holdUntil = (data.live.holds[target] ?: 0L).takeIf { it > now }
    // A hold that has ended starts a new conversation.
    var held by remember(target) { mutableStateOf(false) }
    LaunchedEffect(holdUntil) {
        if (holdUntil != null) held = true
        else if (held) {
            held = false
            model.restart()
        }
    }

    val c = Mw.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        val sideways = maxWidth >= 600.dp && maxHeight < 560.dp
        val tight = maxHeight < 500.dp
        val head: @Composable () -> Unit = { Head(data, target, name, verdict, now, tight) }
        val body: @Composable ColumnScope.() -> Unit = {
            when {
                verdict.close == Close.NONE -> Open(name, onOpen)
                verdict.why == Why.SESSION -> InSession(data, onFocus)
                holdUntil != null -> Held(model, holdUntil, now)
                else -> Talk(model, data, name) {
                    model.takePass()
                    onOpen()
                }
            }
        }
        val foot: @Composable () -> Unit = {
            if (verdict.close != Close.NONE) Foot(onNotNow, onOpen)
        }
        if (sideways) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(244.dp).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.SpaceBetween) {
                    head()
                    foot()
                }
                Column(Modifier.weight(1f).fillMaxHeight(), content = body)
            }
        } else {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize()) {
                head()
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), content = body)
                foot()
            }
        }
    }
}

@Composable
private fun Head(data: AppData, target: String, name: String, verdict: Verdict, now: Long, tight: Boolean) {
    val c = Mw.colors
    val title = when (verdict.close) {
        Close.ALL -> "$name is closed"
        Close.FEEDS -> "The feeds in $name are closed"
        Close.NONE -> "$name is open"
    }
    val opens = data.opensAtFor(target, now)
    Column(Modifier.fillMaxWidth().background(c.case).padding(horizontal = 16.dp, vertical = if (tight) 8.dp else 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                AppIcon(target, 24.dp, Modifier.padding(bottom = 4.dp))
                Text(title, Modifier.semantics { heading() }, style = if (tight) Type.title else Type.head, color = c.faceInk)
            }
            val persona = MinwiseApp.gatekeeper.persona(data.keeper.persona).id
            val height = if (tight) 48.dp else 68.dp
            VoiceCase(persona, Modifier.width(height * if (persona == "coach") 875f / 640 else 587f / 640))
        }
        val why = listOfNotNull(data.reason(verdict).ifEmpty { null }, opens?.let { "It opens ${opening(it, now)}." })
        if (why.isNotEmpty()) Note(why.joinToString(" "), Modifier.padding(top = 4.dp, bottom = 8.dp), c.faceMuted)
        Engraving(onFace = true)
    }
}

@Composable
private fun Foot(onNotNow: () -> Unit, onOpen: () -> Unit) {
    val c = Mw.colors
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        Divide(0.dp)
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.SpaceBetween) {
            LineButton("Not now", onNotNow)
            EmergencyPass(onOpened = onOpen)
        }
    }
}

/** The conversation, then what can be done about it. */
@Composable
private fun ColumnScope.Talk(model: GateModel, data: AppData, name: String, onPass: () -> Unit) {
    val c = Mw.colors
    val gatekeeper = MinwiseApp.gatekeeper
    val scroll = rememberScrollState()
    var text by rememberSaveable(model.target) { mutableStateOf("") }
    val send = {
        model.say(text)
        text = ""
    }
    val offer = model.offer
    LaunchedEffect(model.turns.size, model.thinking, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical = 12.dp),
        Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        Note(data.keeper.name.ifBlank { "Keeper" })
        Said(gatekeeper.greeting(data.keeper, name), mine = false, last = model.turns.isEmpty())
        model.turns.forEachIndexed { i, turn -> Said(turn.text, turn.mine, last = i == model.turns.lastIndex) }
        if (model.thinking) Note("Thinking", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (offer != null && !model.thinking) {
            Column(Modifier.fillMaxWidth().clip(Mw.panel).background(c.case).padding(12.dp)) {
                if (offer > 1) TapePull(model.chosen, { model.chosen = it }, 1..offer, "Length of the pass", tag = "up to $offer", onFace = true, compact = true)
                else TapeBar(1f, 1f, 32.dp, withCase = true, onFace = true)
                MainButton("Open for ${span(model.chosen)}", onPass, Modifier.padding(top = 8.dp))
            }
        }
        if (model.turns.isEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                QUICK.forEach { LineButton(it, { model.say(it) }) }
            }
        }
    }
    Field(
        text, { text = it.take(300) }, if (offer == null) "What for, and how long?" else "Say something else",
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        actions = KeyboardActions(onSend = { send() }),
        inlineLabel = true,
        trailing = { TapIcon(Icons.Send, "Send", send, enabled = text.isNotBlank() && !model.thinking) },
    )
    val caps = gatekeeper.level(data.keeper.level)
    val used = data.countToday(EventKind.PASS, System.currentTimeMillis())
    Note("$used of ${caps.passesPerDay} passes used today", Modifier.padding(vertical = 4.dp))
}

@Composable
private fun Said(text: String, mine: Boolean, last: Boolean) {
    val c = Mw.colors
    if (mine) {
        Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) {
            Text(
                text, Modifier.padding(start = 24.dp).clip(Mw.control).background(c.case).padding(horizontal = 12.dp, vertical = 8.dp),
                style = Type.body, color = c.faceInk,
            )
        }
    } else {
        Text(
            text, Modifier.padding(end = 24.dp).clip(Mw.control).background(c.surface).padding(horizontal = 12.dp, vertical = 8.dp)
                .semantics { if (last) liveRegion = LiveRegionMode.Polite },
            style = if (last) Type.strong else Type.body, color = if (last) c.text else c.muted,
        )
    }
}

/** No tape: a red lock holds the case until the time is up. */
@Composable
private fun ColumnScope.Held(model: GateModel, until: Long, now: Long) {
    val c = Mw.colors
    val tick by rememberNow(1000)
    val left = until - maxOf(tick, now)
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), Arrangement.spacedBy(12.dp, Alignment.Bottom)) {
        model.turns.lastOrNull { !it.mine }?.let { Said(it.text, mine = false, last = true) }
        Row(Modifier.fillMaxWidth().clip(Mw.panel).background(c.stopGround).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Case(true, Modifier.width(64.dp))
            Column(Modifier.weight(1f)) {
                Text(countdown(left), Modifier.semantics { contentDescription = "On hold, ${span(((left + 59_999) / 60_000).toInt())} left" }, style = Type.n56, color = c.stop)
                Text("On hold. You can ask again at ${moment(until, tick)}.", style = Type.body, color = c.text)
            }
        }
    }
}

@Composable
private fun ColumnScope.InSession(data: AppData, onFocus: () -> Unit) {
    val tick by rememberNow(1000)
    val session = data.live.session ?: return
    val phase = session.phaseAt(tick)
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp), Arrangement.Center) {
        Text(countdown(phase.leftMs), style = Type.n72, color = Mw.colors.stop)
        TapeBar(phase.leftMs / 60_000f, session.focusMin.toFloat(), 32.dp, Modifier.padding(top = 8.dp), withCase = true)
        Text(
            if (session.rounds > 1) "Left in round ${phase.round} of ${session.rounds}. A pass does not open a session." else "Left in this session. A pass does not open it.",
            Modifier.padding(top = 16.dp), style = Type.body, color = Mw.colors.muted,
        )
    }
    MainButton("Back to focus", onFocus, Modifier.fillMaxWidth().padding(bottom = 8.dp))
}

@Composable
private fun ColumnScope.Open(name: String, onOpen: () -> Unit) {
    Box(Modifier.weight(1f))
    MainButton("Open $name", onOpen, Modifier.fillMaxWidth().padding(bottom = 16.dp))
}
