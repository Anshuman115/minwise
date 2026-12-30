package app.minwise.gate

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.minwise.data.AppData
import app.minwise.data.Gatekeeper
import app.minwise.data.Store
import app.minwise.data.aiPassesToday
import app.minwise.data.clockAt
import app.minwise.data.countdown
import app.minwise.data.nextCheckFor
import app.minwise.data.opening
import app.minwise.data.opensAtFor
import app.minwise.data.reason
import app.minwise.data.span
import app.minwise.data.spanLeft
import app.minwise.data.time
import app.minwise.data.verdictFor
import app.minwise.engine.Close
import app.minwise.engine.MIN
import app.minwise.engine.Verdict
import app.minwise.engine.Why
import app.minwise.engine.phaseAt
import app.minwise.engine.usesAi
import app.minwise.kit.AppIcon
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Icons
import app.minwise.kit.Light
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.PausedLight
import app.minwise.kit.QuietButton
import app.minwise.kit.RoundButton
import app.minwise.kit.SkyBox
import app.minwise.kit.Slide
import app.minwise.kit.Spinner
import app.minwise.kit.TapIcon
import app.minwise.kit.Tone
import app.minwise.kit.Type
import app.minwise.kit.passLight
import app.minwise.kit.rememberAppName
import app.minwise.kit.rememberNow
import app.minwise.kit.skyGap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the sky at the top of the Gate says: the light on it, the number, and what the number is. */
private class Dial(
    val light: Light = Light(),
    val number: String? = null,
    val size: Float = Type.COUNTING,
    val about: String = "",
    /** What a screen reader hears for the number, where the digits alone would not do. */
    val spoken: String? = null,
    /** The longest pass, while its length is being chosen. */
    val offer: Int? = null,
)

@Composable
fun GateScreen(model: GateModel, onOpen: () -> Unit, onNotNow: () -> Unit, onFocus: () -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    val data by Store.data.collectAsStateWithLifecycle()
    val target = model.target
    val name = rememberAppName(target)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(data, target) {
        while (true) {
            now = System.currentTimeMillis()
            val hold = data.live.holds[target]?.minus(now)?.takeIf { it > 0 }
            delay(listOfNotNull(data.nextCheckFor(target, now), hold).minOrNull() ?: break)
        }
    }
    val verdict = data.verdictFor(target, now)
    val holdUntil = (data.live.holds[target] ?: 0L).takeIf { it > now }
    var heldMs by remember { mutableStateOf<Long?>(null) }
    val dial = dial(model, data, verdict, holdUntil, heldMs, now)
    val closed = verdict.close != Close.NONE
    val asking = closed && verdict.why != Why.SESSION && data.keeper.usesAi
    val pass = {
        model.takePass()
        onOpen()
    }

    val c = Mw.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground).imePadding()) {
        val sideways = maxWidth >= 600.dp && maxHeight < 560.dp
        // Short, whether from the screen, the keyboard or large text: the head gives its room to the talk.
        val tight = maxHeight < 720.dp * fontScale
        val body: @Composable ColumnScope.() -> Unit = {
            when {
                !closed -> Spacer(Modifier.weight(1f))
                verdict.why == Why.SESSION -> Spacer(Modifier.weight(1f))
                !data.keeper.usesAi -> Line()
                else -> Talk(model, data, name, holdUntil)
            }
        }
        val actions: @Composable ColumnScope.() -> Unit = {
            when {
                !closed -> MainButton("Open $name", onOpen, Modifier.fillMaxWidth())
                verdict.why == Why.SESSION -> MainButton("Back to focus", onFocus, Modifier.fillMaxWidth())
                !data.keeper.usesAi -> HoldToOpen(heldMs, { heldMs = it }) { minutes ->
                    model.snooze(minutes)
                    onOpen()
                }
                else -> Ask(model, data, holdUntil, pass)
            }
        }
        val slide = dial.offer?.takeIf { it > 1 }?.let {
            Slide(model.chosen, 1..it, "Length of the pass") { minutes -> model.chosen = minutes }
        }
        val title = when (verdict.close) {
            Close.ALL -> "$name is closed"
            Close.FEEDS -> "The feeds in $name are closed"
            Close.NONE -> "$name is open"
        }
        val why = listOfNotNull(
            data.reason(verdict).ifEmpty { null }.takeIf { closed },
            data.opensAtFor(target, now)?.takeIf { closed && verdict.why != Why.SESSION }?.let { "It opens ${opening(it, now)}." },
        ).joinToString(" ")
        val head: @Composable (Boolean, Dp) -> Unit = { small, gap -> Head(model, target, title, why, dial, small, gap) }
        val ends = slide?.let { "1 min" to span(it.scale) }

        if (sideways) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(320.dp).fillMaxHeight()) {
                    SkyBox(dial.light, Modifier.fillMaxSize(), below = 88.dp, slide = slide, fade = true) {
                        head(true, 0.dp)
                    }
                    if (closed) QuietButton("Not now", onNotNow, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp))
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                        .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    body()
                    actions()
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                val below = if (tight) 40.dp else 72.dp
                val gap = if (tight) 12.dp else skyGap(.17f, 64.dp, 148.dp)
                SkyBox(dial.light, below = below, slide = slide, ends = ends.takeIf { !tight }) { head(tight, gap) }
                Column(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp), content = body)
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                ) {
                    actions()
                    if (closed) QuietButton("Not now", onNotNow, Modifier.padding(top = 4.dp).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun dial(
    model: GateModel, data: AppData, verdict: Verdict, holdUntil: Long?, heldMs: Long?, now: Long,
): Dial {
    val pass = data.live.passes[model.target]?.takeIf { it > now }
    val session = data.live.session
    return when {
        verdict.close == Close.NONE -> if (pass == null) Dial() else {
            val tick by rememberNow(1000)
            val left = (pass - tick).coerceAtLeast(0)
            Dial(passLight(left / MIN.toFloat()), countdown(left), about = "closes at ${time(clockAt(pass).minute)}", spoken = "${spanLeft(left)} left")
        }
        verdict.why == Why.SESSION && session != null -> {
            val tick by rememberNow(1000)
            val phase = session.phaseAt(tick)
            val share = (phase.leftMs.toFloat() / (session.focusMin.coerceAtLeast(1) * MIN)).coerceIn(0f, 1f)
            Dial(
                Light(share, .2f + .7f * share, Tone.COOL), countdown(phase.leftMs),
                about = if (session.rounds > 1) "Left in round ${phase.round} of ${session.rounds}. A pass does not open a session." else "Left in this session. A pass does not open it.",
                spoken = "${spanLeft(phase.leftMs)} left",
            )
        }
        !data.keeper.usesAi -> {
            val minutes = heldMs?.let { Gatekeeper.keeper.snoozeMinutes(it / 1000.0) } ?: 0
            Dial(passLight(minutes.toFloat()), "$minutes", Type.LARGE, if (minutes > 0) "min, until ${until(now, minutes)}" else "min")
        }
        holdUntil != null -> {
            val tick by rememberNow(1000)
            val left = (holdUntil - tick).coerceAtLeast(0)
            Dial(
                PausedLight, countdown(left), about = "A short pause after three times no. Then you can go on.",
                spoken = "Paused, ${spanLeft(left)} left",
            )
        }
        model.offer != null && !model.thinking -> Dial(
            passLight(model.chosen.toFloat(), model.offer!!.toFloat()), "${model.chosen}", Type.LARGE, "min, until ${until(now, model.chosen)}",
            spoken = span(model.chosen), offer = model.offer,
        )
        // Before a pass there is nothing to count, so the sky is just dark.
        else -> Dial()
    }
}

private fun until(now: Long, minutes: Int) = time(clockAt(now + minutes * MIN).minute)

/** The logo, what is closed and the number, over the horizon. */
@Composable
private fun Head(model: GateModel, target: String, title: String, why: String, dial: Dial, small: Boolean, gap: Dp) {
    val c = Mw.colors
    Column(
        Modifier.widthIn(max = 480.dp).fillMaxWidth().statusBarsPadding().padding(start = 24.dp, top = if (small) 8.dp else 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(target, if (small) 28.dp else 48.dp)
        Text(
            title, Modifier.padding(top = if (small) 4.dp else 12.dp).semantics { heading() },
            style = Type.title, color = c.text, textAlign = TextAlign.Center,
        )
        if (why.isNotEmpty()) Text(why, Modifier.padding(top = 4.dp), style = Type.small, color = c.muted, textAlign = TextAlign.Center)
        // Some sky stays where the number would be, so the horizon hardly moves when an offer arrives.
        if (dial.number == null && !small) Spacer(Modifier.height(72.dp))
        if (dial.number != null) Row(Modifier.fillMaxWidth().padding(top = if (small) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val offer = dial.offer?.takeIf { it > 1 }
            if (offer != null) RoundButton(Icons.Minus, "One minute less", { model.chosen-- }, enabled = model.chosen > 1) else Spacer(Modifier.size(44.dp))
            Num(
                dial.number, if (small) 44f else dial.size,
                Modifier.weight(1f).then(if (dial.spoken == null) Modifier else Modifier.semantics { contentDescription = dial.spoken }),
            )
            if (offer != null) RoundButton(Icons.Plus, "One minute more", { model.chosen++ }, enabled = model.chosen < offer) else Spacer(Modifier.size(44.dp))
        }
        if (dial.about.isNotEmpty()) Text(dial.about, style = Type.small, color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(gap))
    }
}

/** What was said so far, newest at the bottom. */
@Composable
private fun ColumnScope.Talk(model: GateModel, data: AppData, name: String, holdUntil: Long?) {
    val c = Mw.colors
    val gatekeeper = Gatekeeper.keeper
    val scroll = rememberScrollState()
    LaunchedEffect(model.turns.size, model.thinking, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 12.dp), Arrangement.spacedBy(10.dp)) {
        Note(data.keeper.name.ifBlank { "Keeper" })
        Said(gatekeeper.greeting(data.keeper, name), mine = false, last = model.turns.isEmpty())
        model.turns.forEachIndexed { i, turn -> Said(turn.text, turn.mine, last = i == model.turns.lastIndex) }
        if (model.thinking && model.problem == null) {
            Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Spinner(c.muted)
                Note("Thinking")
            }
        }
        model.problem?.let {
            Column(Modifier.fillMaxWidth().clip(Mw.box).background(c.stopGround).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text("$it Nothing opens without an answer.", style = Type.body, color = c.text)
                GlassButton(if (model.thinking) "Trying again" else "Try again", model::ask, Modifier.padding(top = 12.dp), busy = model.thinking)
            }
        }
        if (holdUntil == null && model.turns.isEmpty()) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                gatekeeper.quick.forEach { GlassButton(it, { model.say(it) }) }
            }
        }
    }
}

/** The pass on offer, the reply, and how many passes there were. Nothing while the chat is paused. */
@Composable
private fun ColumnScope.Ask(model: GateModel, data: AppData, holdUntil: Long?, onPass: () -> Unit) {
    if (holdUntil != null) return
    var text by rememberSaveable(model.target) { mutableStateOf("") }
    val send = {
        model.say(text)
        text = ""
    }
    val offer = model.offer
    if (offer != null && !model.thinking) MainButton("Open for ${span(model.chosen)}", onPass, Modifier.padding(bottom = 12.dp).fillMaxWidth())
    Field(
        text, { text = it.take(300) }, if (offer == null) "What for, and how long?" else "Say something else",
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        actions = KeyboardActions(onSend = { send() }),
        inlineLabel = true,
        trailing = { TapIcon(Icons.Send, "Send", send, enabled = text.isNotBlank() && !model.thinking) },
    )
    val used = data.aiPassesToday(System.currentTimeMillis())
    if (used > 0) Note(if (used == 1) "1 pass today" else "$used passes today", Modifier.padding(top = 8.dp))
}

/** Without an AI: one of the keeper's lines. */
@Composable
private fun ColumnScope.Line() {
    val line = remember { Gatekeeper.lines.random() }
    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp), Alignment.TopCenter) {
        Text(line, style = Type.speech, color = Mw.colors.text, textAlign = TextAlign.Center)
    }
}

/** Opens without a reason, for as long as the button was held. */
@Composable
private fun HoldToOpen(heldMs: Long?, onHeld: (Long?) -> Unit, onOpen: (Int) -> Unit) {
    val c = Mw.colors
    val open by rememberUpdatedState(onOpen)
    val held by rememberUpdatedState(onHeld)
    val minutes = heldMs?.let { Gatekeeper.keeper.snoozeMinutes(it / 1000.0) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().clip(Mw.main).background(c.fill).heightIn(min = 56.dp)
            .drawBehind { drawRect(c.onFill.copy(alpha = .16f), size = Size(size.width * ((heldMs ?: 0) / 5000f).coerceAtMost(1f), size.height)) }
            .semantics {
                role = Role.Button
                // A screen reader cannot hold, so it gets the shortest pass.
                onClick("Open for 1 min") {
                    open(1)
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val start = SystemClock.uptimeMillis()
                    val clock = scope.launch {
                        while (true) {
                            held(SystemClock.uptimeMillis() - start)
                            delay(100)
                        }
                    }
                    try {
                        waitForUpOrCancellation()
                        val earned = Gatekeeper.keeper.snoozeMinutes((SystemClock.uptimeMillis() - start) / 1000.0)
                        if (earned > 0) open(earned)
                    } finally {
                        clock.cancel()
                        held(null)
                    }
                }
            },
        Alignment.Center,
    ) {
        Text(
            when (minutes) {
                null -> "Hold to open"
                0 -> "Keep holding"
                else -> "Let go to open for ${span(minutes)}"
            },
            style = Type.button, color = c.onFill,
        )
    }
    Text(
        "The longer you hold, the longer it opens. From 1 min to 1 h.", Modifier.padding(top = 8.dp).fillMaxWidth(),
        style = Type.small, color = c.muted, textAlign = TextAlign.Center,
    )
}

@Composable
private fun Said(text: String, mine: Boolean, last: Boolean) {
    val c = Mw.colors
    if (mine) {
        Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) {
            Text(
                text,
                Modifier.padding(start = 40.dp).clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)).background(c.glass).padding(horizontal = 14.dp, vertical = 8.dp),
                style = Type.body, color = c.text,
            )
        }
    } else {
        Text(
            text, Modifier.padding(end = 16.dp).semantics { if (last) liveRegion = LiveRegionMode.Polite },
            style = Type.speech, color = if (last) c.text else c.muted,
        )
    }
}
