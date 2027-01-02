package app.minwise.gate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.minwise.apps.AppIcon
import app.minwise.apps.rememberAppName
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
import app.minwise.engine.Keeper
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Limits
import app.minwise.engine.Session
import app.minwise.engine.Turn
import app.minwise.engine.Why
import app.minwise.engine.holdFirst
import app.minwise.engine.holdMore
import app.minwise.engine.phaseAt
import app.minwise.engine.usesAi
import app.minwise.kit.Dial
import app.minwise.kit.Dim
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.HoldButton
import app.minwise.kit.Icons
import app.minwise.kit.Ink
import app.minwise.kit.LogoSize
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.QuietButton
import app.minwise.kit.Slide
import app.minwise.kit.Space
import app.minwise.kit.Spinner
import app.minwise.kit.TapIcon
import app.minwise.kit.Type
import app.minwise.kit.gateCard
import app.minwise.kit.rememberNow
import kotlinx.coroutines.delay

/** A card in the middle, with the closed app behind it. [blurred] is whether this phone can blur that app. */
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
    val offer = model.offer

    // Without the blur, what is behind must not be readable.
    Box(
        Modifier.fillMaxSize().background(if (blurred) Ink.veil else Ink.veilSolid)
            .clickable(remember { MutableInteractionSource() }, null, enabled = false) {}
            .safeDrawingPadding().imePadding().padding(horizontal = Space.xl, vertical = Space.md),
        Alignment.Center,
    ) {
        val session = data.live.session
        when {
            verdict.close == Close.NONE -> Card { Open(name, data.live.passes[target]?.takeIf { it > now }, onOpen) }
            verdict.why == Why.SESSION && session != null -> Card { InFocus(session, onFocus, onNotNow) }
            !data.keeper.usesAi -> Hold(target, data.keeper, onNotNow) { minutes ->
                model.pass(minutes, byAi = false)
                onOpen()
            }
            offer != null && holdUntil == null -> Offer(model, offer, onNotNow) {
                model.pass(model.chosen, byAi = true)
                onOpen()
            }
            model.turns.isEmpty() && holdUntil == null -> Question(model, name, onNotNow)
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
private fun Card(width: Dp = Dim.card, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = width).fillMaxWidth().gateCard().verticalScroll(rememberScrollState()).padding(Space.xl),
        Arrangement.spacedBy(Space.lg),
        Alignment.CenterHorizontally,
        content,
    )
}

/** On a phone held sideways a card has its parts side by side, so nothing has to be scrolled. */
@Composable
private fun isLow() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < Dim.low

@Composable
private fun WideCard(content: @Composable RowScope.() -> Unit) = Card(width = Dim.form) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Things that stand [gap] apart inside a card. */
@Composable
private fun Group(gap: Dp, content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally, content = content)

@Composable
private fun Leave(text: String, onClick: () -> Unit) = QuietButton(text, onClick, Modifier.fillMaxWidth(), color = Mw.colors.text, minHeight = Dim.tap)

@Composable
private fun Asked(text: String) {
    Text(
        text, Modifier.semantics { heading() },
        // A model may say more than a title holds.
        style = if (text.length > 60) Type.sentence else Type.question, color = Mw.colors.text, textAlign = TextAlign.Center,
    )
}

@Composable
private fun Question(model: GateModel, name: String, onNotNow: () -> Unit) {
    val title = @Composable {
        AppIcon(model.target, LogoSize.lg)
        Asked("What do you need on $name?")
    }
    if (isLow()) WideCard {
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.lg), Alignment.CenterHorizontally) {
            title()
            Leave("Not now", onNotNow)
        }
        Box(Modifier.weight(1f)) { Answers(model) }
    } else Card {
        Group(Space.xl) {
            Group(Space.lg) { title() }
            Answers(model)
        }
        Leave("Not now", onNotNow)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Answers(model: GateModel) {
    val c = Mw.colors
    Group(Space.sm) {
        // Beside a keyboard there is no room for them, and whoever types has passed them by.
        if (!WindowInsets.isImeVisible) Gatekeeper.keeper.quick.forEach { answer ->
            Row(
                Modifier.fillMaxWidth().clip(Mw.control).background(c.glass).clickable(role = Role.Button) { model.say(answer) }
                    .heightIn(min = Dim.control).padding(horizontal = Space.lg, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(answer, Modifier.weight(1f), style = Type.body, color = c.text)
                Icon(Icons.Next, null, tint = c.text)
            }
        }
        Answer(model, "Something else")
    }
}

@Composable
private fun Answer(model: GateModel, hint: String) {
    var text by rememberSaveable(model.target) { mutableStateOf("") }
    val send = { if (model.say(text)) text = "" }
    Field(
        text, { text = it.take(300) }, hint,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        actions = KeyboardActions(onSend = { send() }),
        inlineLabel = true,
        trailing = {
            val ready = text.isNotBlank() && !model.thinking
            val c = Mw.colors
            TapIcon(
                Icons.Send, "Send", send, Modifier.clip(Mw.inner).background(if (ready) c.fill else c.glass),
                tint = if (ready) c.onFill else c.text, enabled = ready,
            )
        },
    )
}

/** The card of a dial. */
@Composable
private fun DialCard(slide: Slide, onNotNow: () -> Unit, title: @Composable () -> Unit, action: @Composable () -> Unit) {
    val unit = if (slide.value == 1) "minute" else "minutes"
    if (isLow()) WideCard {
        Dial(slide, unit)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.lg), Alignment.CenterHorizontally) {
            title()
            action()
            Leave("Not now", onNotNow)
        }
    } else Card {
        title()
        Dial(slide, unit)
        action()
        Leave("Not now", onNotNow)
    }
}

/** The model said yes. Its minutes are the most the dial gives. */
@Composable
private fun Offer(model: GateModel, most: Int, onNotNow: () -> Unit, onPass: () -> Unit) = DialCard(
    Slide(model.chosen, 1..most, "Length of the pass", scale = Limits.MAX_PASS) { model.chosen = it }, onNotNow,
    title = { Asked(model.turns.last().text) },
) { MainButton("Open for ${span(model.chosen)}", onPass, Modifier.fillMaxWidth()) }

/** Without an AI: set the minutes, then hold for them. */
@Composable
private fun Hold(target: String, keeper: KeeperConfig, onNotNow: () -> Unit, onPass: (Int) -> Unit) {
    var minutes by rememberSaveable(target) { mutableIntStateOf(Limits.FIRST_PASS) }
    val seconds = Keeper.holdSeconds(minutes, keeper.holdFirst, keeper.holdMore)
    DialCard(
        Slide(minutes, 1..Limits.MAX_PASS, "Length of the pass") { minutes = it }, onNotNow,
        title = {
            AppIcon(target, LogoSize.lg)
            Asked("How long do you need?")
        },
    ) { HoldButton("Hold for $seconds seconds", "Keep holding", seconds * 1000, Ink.holdFill, Modifier.fillMaxWidth()) { onPass(minutes) } }
}

/** What was said, newest at the bottom. The answer to a no goes here too. */
@Composable
private fun Chat(model: GateModel, data: AppData, name: String, state: String, holdUntil: Long?) {
    val c = Mw.colors
    val scroll = rememberScrollState()
    LaunchedEffect(model.turns.size, model.thinking, model.problem, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Group(Space.xl) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
            AppIcon(model.target, LogoSize.md)
            Text(name, Modifier.semantics { heading() }, style = Type.label, color = c.text)
            Note(state, Modifier.weight(1f), color = c.text, align = TextAlign.End)
        }
        Column(
            Modifier.heightIn(max = Dim.chat).fillMaxWidth().verticalScroll(scroll),
            Arrangement.spacedBy(Space.sm),
        ) {
            Bubble(Turn(mine = false, text = Gatekeeper.keeper.run { greeting(level(data.keeper.level), name) }))
            model.turns.forEachIndexed { i, turn -> Bubble(turn, Modifier.semantics { if (i == model.turns.lastIndex && !turn.mine) liveRegion = LiveRegionMode.Polite }) }
            if (model.thinking) Row(
                Modifier.clip(Mw.control).background(c.glass).padding(horizontal = Space.lg, vertical = Space.md)
                    .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Thinking" },
            ) { Spinner(c.text) }
            model.problem?.let {
                Column(
                    Modifier.fillMaxWidth().clip(Mw.control).background(c.stopGround).padding(Space.lg).semantics { liveRegion = LiveRegionMode.Polite },
                    Arrangement.spacedBy(Space.md),
                ) {
                    Text("$it Nothing opens without an answer.", style = Type.body, color = c.text)
                    GlassButton("Try again", model::ask)
                }
            }
        }
    }
    if (holdUntil == null) Answer(model, "Reply")
    else {
        val tick by rememberNow(1000)
        val left = (holdUntil - tick).coerceAtLeast(0)
        Text(
            "You can go on in ${countdown(left)}", Modifier.semantics { contentDescription = "You can go on in ${spanLeft(left)}" },
            style = Type.body, color = c.text,
        )
    }
}

/** One message: the user's own on the right and light, the Gatekeeper's on the left. */
@Composable
fun Bubble(turn: Turn, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Box(modifier.fillMaxWidth(), if (turn.mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            turn.text,
            Modifier.padding(start = if (turn.mine) Space.x3 else Space.none, end = if (turn.mine) Space.none else Space.x3).clip(Mw.control)
                .background(if (turn.mine) c.fill else c.glass).padding(horizontal = Space.lg, vertical = Space.md),
            style = Type.body, color = if (turn.mine) c.onFill else c.text,
        )
    }
}

@Composable
private fun InFocus(session: Session, onFocus: () -> Unit, onNotNow: () -> Unit) {
    val now by rememberNow(1000)
    val phase = session.phaseAt(now)
    Group(Space.xl) {
        Group(Space.lg) {
            Asked("Focus is on")
            Group(Space.xs) {
                Num(countdown(phase.leftMs), Type.TIMER, Modifier.fillMaxWidth().semantics { contentDescription = "${spanLeft(phase.leftMs)} left" })
                Text("until ${time(clockAt(now + phase.leftMs).minute)}", style = Type.body, color = Mw.colors.text, textAlign = TextAlign.Center)
            }
        }
        MainButton("Back to focus", onFocus, Modifier.fillMaxWidth())
    }
    Leave("Not now", onNotNow)
}

/** It opened while the card was up: by itself, or with a pass. */
@Composable
private fun Open(name: String, passUntil: Long?, onOpen: () -> Unit) = Group(Space.xl) {
    Group(Space.xs) {
        Asked("$name is open")
        if (passUntil != null) Text("until ${time(clockAt(passUntil).minute)}", style = Type.body, color = Mw.colors.text)
    }
    MainButton("Open $name", onOpen, Modifier.fillMaxWidth())
}
