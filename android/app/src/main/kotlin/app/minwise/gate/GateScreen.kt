package app.minwise.gate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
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
import app.minwise.data.clockAt
import app.minwise.data.countdown
import app.minwise.data.moment
import app.minwise.data.nextCheckFor
import app.minwise.data.opensAtFor
import app.minwise.data.span
import app.minwise.data.spanLeft
import app.minwise.data.time
import app.minwise.data.verdictFor
import app.minwise.engine.Close
import app.minwise.engine.Session
import app.minwise.engine.Turn
import app.minwise.engine.Why
import app.minwise.engine.phaseAt
import app.minwise.engine.usesAi
import app.minwise.kit.AppIcon
import app.minwise.kit.Dial
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.HoldButton
import app.minwise.kit.Icons
import app.minwise.kit.Look
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.QuietButton
import app.minwise.kit.Slide
import app.minwise.kit.Spinner
import app.minwise.kit.TapIcon
import app.minwise.kit.Type
import app.minwise.kit.glow
import app.minwise.kit.rememberAppName
import app.minwise.kit.rememberNow
import kotlinx.coroutines.delay

/** What the dial stands on before anybody turns it. */
private const val FIRST_MINUTES = 5
private val HoldFill = Color(0xFF7164D6)

/** A card in the middle, with the closed app behind it. [blurred] is whether that app is out of focus. */
@Composable
fun GateScreen(model: GateModel, blurred: Boolean, onOpen: () -> Unit, onNotNow: () -> Unit, onFocus: () -> Unit) {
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
    val offer = model.offer.takeIf { !model.thinking }

    // Without the blur, what is behind must not be readable.
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0E1216).copy(alpha = if (blurred) .55f else .93f))
            .clickable(remember { MutableInteractionSource() }, null, enabled = false) {}
            .safeDrawingPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        val session = data.live.session
        when {
            verdict.close == Close.NONE -> Card { Open(name, data.live.passes[target]?.takeIf { it > now }, onOpen) }
            verdict.why == Why.SESSION && session != null -> Card { InFocus(session, name, onFocus, onNotNow) }
            !data.keeper.usesAi -> Hold(target, onNotNow) { minutes ->
                model.passFor(minutes)
                onOpen()
            }
            offer != null && holdUntil == null -> Offer(model, offer, onNotNow) {
                model.takePass()
                onOpen()
            }
            model.turns.isEmpty() && holdUntil == null -> Card {
                Question(model, name)
                Leave("Not now", onNotNow)
            }
            else -> Card {
                val opens = data.opensAtFor(target, now)
                val state = (if (verdict.close == Close.FEEDS) "Feeds closed" else "Closed") + (opens?.let { " until ${moment(it, now)}" } ?: " all day")
                Chat(model, data, name, state, holdUntil)
                Leave("Leave it closed", onNotNow)
            }
        }
    }
}

@Composable
private fun Card(width: Dp = 420.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = width).fillMaxWidth().clip(Mw.card)
            .drawBehind {
                drawRect(Look.gate.ground)
                glow(Look.gate.glow, .5f, 0f, 1f, .58f)
            }
            .verticalScroll(rememberScrollState()).padding(start = 22.dp, top = 26.dp, end = 22.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun Leave(text: String, onClick: () -> Unit) = QuietButton(text, onClick, Modifier.padding(top = 4.dp).fillMaxWidth(), color = Mw.colors.text)

@Composable
private fun Asked(text: String, top: Dp = 14.dp) {
    Text(
        text, Modifier.padding(top = top).padding(horizontal = 6.dp).semantics { heading() },
        // A model may say more than a title holds.
        style = if (text.length > 60) Type.sentence else Type.question, color = Mw.colors.text, textAlign = TextAlign.Center,
    )
}

@Composable
private fun ColumnScope.Question(model: GateModel, name: String) {
    val c = Mw.colors
    AppIcon(model.target, 44.dp)
    Asked("What do you need on $name?")
    Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(8.dp)) {
        Gatekeeper.keeper.quick.forEach { answer ->
            Row(
                Modifier.fillMaxWidth().clip(Mw.control).background(c.glass).clickable(role = Role.Button) { model.say(answer) }
                    .heightIn(min = 52.dp).padding(start = 18.dp, top = 8.dp, end = 14.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(answer, Modifier.weight(1f), style = Type.body, color = c.text)
                Icon(Icons.Next, null, tint = c.text)
            }
        }
    }
    Answer(model, "Something else", Modifier.padding(top = 14.dp))
}

@Composable
private fun Answer(model: GateModel, hint: String, modifier: Modifier = Modifier) {
    var text by rememberSaveable(model.target) { mutableStateOf("") }
    val send = {
        model.say(text)
        text = ""
    }
    Field(
        text, { text = it.take(300) }, hint, modifier,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        actions = KeyboardActions(onSend = { send() }),
        inlineLabel = true,
        trailing = {
            val ready = text.isNotBlank() && !model.thinking
            val c = Mw.colors
            TapIcon(
                Icons.Send, "Send", send, Modifier.clip(RoundedCornerShape(12.dp)).background(if (ready) c.fill else c.glass),
                tint = if (ready) c.onFill else c.text, enabled = ready,
            )
        },
    )
}

/** The card of a dial. On a phone held sideways the dial stands beside its button, so nothing has to be scrolled. */
@Composable
private fun DialCard(slide: Slide, onNotNow: () -> Unit, title: @Composable () -> Unit, action: @Composable () -> Unit) {
    val unit = if (slide.value == 1) "minute" else "minutes"
    val low = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    if (low) Card(width = 640.dp) {
        Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            Dial(slide, unit)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                title()
                Box(Modifier.padding(top = 20.dp)) { action() }
                Leave("Not now", onNotNow)
            }
        }
    } else Card {
        title()
        Dial(slide, unit, Modifier.padding(vertical = 14.dp))
        action()
        Leave("Not now", onNotNow)
    }
}

/** The model said yes. Its minutes are the most the dial gives. */
@Composable
private fun Offer(model: GateModel, most: Int, onNotNow: () -> Unit, onPass: () -> Unit) = DialCard(
    Slide(model.chosen, 1..most, "Length of the pass", scale = Gatekeeper.keeper.maxPass) { model.chosen = it }, onNotNow,
    title = { Asked(model.turns.last().text, top = 4.dp) },
) { MainButton("Open for ${span(model.chosen)}", onPass, Modifier.fillMaxWidth()) }

/** Without an AI: set the minutes, then hold for them. */
@Composable
private fun Hold(target: String, onNotNow: () -> Unit, onPass: (Int) -> Unit) {
    val keeper = Gatekeeper.keeper
    var minutes by rememberSaveable(target) { mutableIntStateOf(FIRST_MINUTES) }
    val seconds = keeper.holdSeconds(minutes)
    DialCard(
        Slide(minutes, 1..keeper.maxPass, "Length of the pass") { minutes = it }, onNotNow,
        title = {
            AppIcon(target, 44.dp)
            Asked("How long do you need?")
        },
    ) { HoldButton("Hold for $seconds seconds", "Keep holding", seconds * 1000, HoldFill, Modifier.fillMaxWidth()) { onPass(minutes) } }
}

/** What was said, newest at the bottom. The answer to a no goes here too. */
@Composable
private fun Chat(model: GateModel, data: AppData, name: String, state: String, holdUntil: Long?) {
    val c = Mw.colors
    val scroll = rememberScrollState()
    LaunchedEffect(model.turns.size, model.thinking, model.problem, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        AppIcon(model.target, 30.dp)
        Text(name, Modifier.semantics { heading() }, style = Type.label, color = c.text)
        Note(state, Modifier.weight(1f), color = c.text, align = TextAlign.End)
    }
    Column(
        Modifier.padding(top = 20.dp, bottom = 16.dp).heightIn(max = 320.dp).fillMaxWidth().verticalScroll(scroll),
        Arrangement.spacedBy(10.dp),
    ) {
        Bubble(Turn(mine = false, text = Gatekeeper.keeper.greeting(data.keeper, name)))
        model.turns.forEachIndexed { i, turn -> Bubble(turn, Modifier.semantics { if (i == model.turns.lastIndex && !turn.mine) liveRegion = LiveRegionMode.Polite }) }
        if (model.thinking && model.problem == null) Row(
            Modifier.clip(BubbleShape).background(c.glass).padding(horizontal = 16.dp, vertical = 13.dp)
                .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Thinking" },
        ) { Spinner(c.text) }
        model.problem?.let {
            Column(Modifier.fillMaxWidth().clip(BubbleShape).background(c.stopGround).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text("$it Nothing opens without an answer.", style = Type.body, color = c.text)
                GlassButton(if (model.thinking) "Trying again" else "Try again", model::ask, Modifier.padding(top = 12.dp), busy = model.thinking)
            }
        }
    }
    if (holdUntil == null) Answer(model, "Reply")
    else {
        val tick by rememberNow(1000)
        val left = (holdUntil - tick).coerceAtLeast(0)
        Text(
            "You can go on in ${countdown(left)}", Modifier.padding(vertical = 14.dp).semantics { contentDescription = "You can go on in ${spanLeft(left)}" },
            style = Type.body, color = c.text,
        )
    }
}

private val BubbleShape = RoundedCornerShape(18.dp)

/** One message: the user's own on the right and light, the Gatekeeper's on the left. */
@Composable
fun Bubble(turn: Turn, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Box(modifier.fillMaxWidth(), if (turn.mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            turn.text,
            Modifier.padding(start = if (turn.mine) 44.dp else 0.dp, end = if (turn.mine) 0.dp else 44.dp).clip(BubbleShape)
                .background(if (turn.mine) c.fill else c.glass).padding(horizontal = 16.dp, vertical = 11.dp),
            style = Type.body, color = if (turn.mine) c.onFill else c.text,
        )
    }
}

@Composable
private fun InFocus(session: Session, name: String, onFocus: () -> Unit, onNotNow: () -> Unit) {
    val now by rememberNow(1000)
    val phase = session.phaseAt(now)
    Asked("Focus is on", top = 4.dp)
    Num(countdown(phase.leftMs), 72f, Modifier.padding(top = 14.dp).fillMaxWidth().semantics { contentDescription = "${spanLeft(phase.leftMs)} left" })
    Text(
        "$name opens at ${time(clockAt(now + phase.leftMs).minute)}", Modifier.padding(top = 4.dp, bottom = 24.dp),
        style = Type.body, color = Mw.colors.text, textAlign = TextAlign.Center,
    )
    MainButton("Back to focus", onFocus, Modifier.fillMaxWidth())
    Leave("Not now", onNotNow)
}

/** It opened while the card was up: by itself, or with a pass. */
@Composable
private fun Open(name: String, passUntil: Long?, onOpen: () -> Unit) {
    Asked("$name is open", top = 4.dp)
    if (passUntil != null) Text("until ${time(clockAt(passUntil).minute)}", Modifier.padding(top = 4.dp), style = Type.body, color = Mw.colors.text)
    MainButton("Open $name", onOpen, Modifier.padding(top = 24.dp, bottom = 10.dp).fillMaxWidth())
}
