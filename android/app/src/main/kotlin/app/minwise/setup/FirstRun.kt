package app.minwise.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.minwise.access.AccessList
import app.minwise.access.rememberAccess
import app.minwise.apps.AppPicker
import app.minwise.data.span
import app.minwise.data.windowText
import app.minwise.engine.Limits
import app.minwise.engine.Stretch
import app.minwise.engine.WORK_HOURS
import app.minwise.kit.ChoiceRow
import app.minwise.kit.Dim
import app.minwise.kit.Divide
import app.minwise.kit.GlassButton
import app.minwise.kit.Heading
import app.minwise.kit.HoursStrip
import app.minwise.kit.IconSize
import app.minwise.kit.Ink
import app.minwise.kit.LineSlider
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Panel
import app.minwise.kit.Photo
import app.minwise.kit.QuietButton
import app.minwise.kit.Space
import app.minwise.kit.Type
import app.minwise.kit.minutesSlide
import app.minwise.kit.photo
import app.minwise.kit.rememberPhoto
import app.minwise.rules.ClosePicker
import app.minwise.setup.SetupState.Plan

@Composable
fun FirstRun() {
    val state = rememberSaveable(saver = SetupState.Saver) { SetupState() }
    val step = state.step
    val plan = state.plan
    val back = { state.back(step) }
    val next = { state.next(step) }
    BackHandler(step > 0, back)

    when (step) {
        0 -> StepPage(
            step, "Which apps take your time?", "Next you choose whether only their feeds close, or the whole app.",
            next = "Next", enabled = state.apps.isNotEmpty(), onNext = next, skip = "Skip setup", onSkip = state::skip, scrolls = false,
        ) { AppPicker(state.apps, { state.apps = it }, Modifier.weight(1f)) }

        1 -> StepPage(
            step, "What should close, and when?", null,
            next = "Next", onNext = next, skip = "Back", onSkip = back,
        ) {
            Heading("What closes", first = true)
            ClosePicker(state.close, state.apps) { state.close = it }
            Heading("When")
            Panel {
                ChoiceRow(plan == Plan.HOURS, { state.plan = Plan.HOURS }) {
                    Text("At set hours", style = Type.row, color = Mw.colors.text)
                    Note("${windowText(WORK_HOURS)}, Monday to Friday")
                    HoursStrip(listOf(Stretch(WORK_HOURS.start, WORK_HOURS.end)), Mw.colors.accent, Modifier.padding(top = Space.md).clearAndSetSemantics {})
                }
                Divide(RADIO_TEXT)
                ChoiceRow(plan == Plan.ALWAYS, { state.plan = Plan.ALWAYS }) {
                    Text("Always", style = Type.row, color = Mw.colors.text)
                    Note("Open only while you have a pass")
                }
                Divide(RADIO_TEXT)
                ChoiceRow(plan == Plan.LIMIT, { state.plan = Plan.LIMIT }) {
                    Text("After a daily limit", style = Type.row, color = Mw.colors.text)
                    Note("Open until the minutes are used, then closed until midnight")
                }
            }
            if (plan == Plan.LIMIT) {
                // It appears below the screen's edge.
                val view = remember { BringIntoViewRequester() }
                LaunchedEffect(view) { view.bringIntoView() }
                Column(Modifier.bringIntoViewRequester(view)) {
                    Text("${span(state.limit)} a day", Modifier.padding(top = Space.xl), style = Type.word, color = Mw.colors.text)
                    LineSlider(
                        minutesSlide(state.limit, Limits.LIMIT_FROM..Limits.LIMIT_TO, "Daily limit", state = { "${span(it)} a day" }) { state.limit = it },
                    )
                }
            }
            Note("You can change all of this later in Rules, also for one app at a time.", Modifier.padding(top = Space.lg))
        }

        else -> {
            val access = rememberAccess()
            StepPage(
                step, "Let Minwise close them", null,
                next = if (access.service) "Done" else "Finish without it", quiet = !access.service, onNext = state::finish, skip = "Back", onSkip = back,
            ) {
                Text(
                    "Android calls this accessibility access. With it Minwise sees which app is in front, and in the apps you chose it looks for the feed " +
                        "by the names of the parts on screen. It does not read or keep your messages, what you type or your passwords, and nothing about your screen leaves this phone.",
                    Modifier.padding(bottom = Space.xl), style = Type.body, color = Mw.colors.text,
                )
                AccessList(access)
            }
        }
    }
}

/** Where the words of a choice start, past its radio button. */
private val RADIO_TEXT = Space.lg + IconSize.md + Space.lg

@Composable
private fun StepPage(
    step: Int,
    title: String,
    about: String?,
    next: String,
    onNext: () -> Unit,
    skip: String,
    onSkip: () -> Unit,
    enabled: Boolean = true,
    quiet: Boolean = false,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Mw.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground).imePadding()) {
        val wide = maxWidth >= Dim.short && maxHeight < Dim.short
        val tight = maxHeight < Dim.short && !wide
        val hero: @Composable (Modifier) -> Unit = { modifier ->
            // The mountains stand behind the title and end in the ground of the page.
            Column(modifier.photo(rememberPhoto(Photo.PEAK, isWide = !wide), cover = wide)) {
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(start = Space.lg, top = Space.lg, end = Space.lg, bottom = if (tight) Space.sm else Space.lg),
                ) {
                    Row(
                        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Step ${step + 1} of ${SetupState.STEPS}" },
                        Arrangement.spacedBy(Space.sm),
                    ) {
                        repeat(SetupState.STEPS) {
                            Box(Modifier.weight(1f).height(Dim.track).background(if (it <= step) c.text else Ink.track, Mw.pill))
                        }
                    }
                    Text(
                        title, Modifier.padding(top = if (tight) Space.md else Space.x5).semantics { heading() },
                        style = if (tight) Type.title else Type.head, color = c.text,
                    )
                    if (about != null) Text(about, Modifier.padding(top = Space.md), style = Type.body, color = c.text)
                }
            }
        }
        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.navigationBarsPadding()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = Space.lg, vertical = Space.sm),
                    content = content,
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
                    QuietButton(skip, onSkip)
                    if (quiet) GlassButton(next, onNext, Modifier.weight(1f)) else MainButton(next, onNext, Modifier.weight(1f), enabled = enabled)
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
                hero(Modifier.width(Dim.narrow).fillMaxHeight())
                controls(Modifier.weight(1f).fillMaxHeight().statusBarsPadding())
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                hero(Modifier.fillMaxWidth())
                controls(Modifier.weight(1f).widthIn(max = Dim.form).fillMaxWidth())
            }
        }
    }
}
