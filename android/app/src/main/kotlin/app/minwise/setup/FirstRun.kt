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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.minwise.access.AccessList
import app.minwise.access.rememberAccess
import app.minwise.data.list
import app.minwise.data.windowText
import app.minwise.engine.MY_HOURS
import app.minwise.engine.inWindows
import app.minwise.engine.stretches
import app.minwise.kit.AppPicker
import app.minwise.kit.Case
import app.minwise.kit.ChoiceRow
import app.minwise.kit.DayTape
import app.minwise.kit.Divide
import app.minwise.kit.Engraving
import app.minwise.kit.HeroCase
import app.minwise.kit.LineButton
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Panel
import app.minwise.kit.QuietButton
import app.minwise.kit.TapePull
import app.minwise.kit.Type
import app.minwise.setup.SetupState.Plan

@Composable
fun FirstRun() {
    val state = rememberSaveable(saver = SetupState.Saver) { SetupState() }
    val step = state.step
    val plan = state.plan
    BackHandler(step > 0, state::back)

    when (step) {
        0 -> StepPage(
            step, "Which feeds take your time?", "Minwise closes the feed and leaves the rest open: a post someone sent you, a search, a message.",
            next = "Next", enabled = state.apps.isNotEmpty(), onNext = state::next, skip = "Skip setup", onSkip = state::finish, scrolls = false,
        ) { AppPicker(state.apps, { state.apps = it }, Modifier.weight(1f)) }

        1 -> StepPage(
            step, "When should they close?", null,
            next = "Next", onNext = state::next, skip = "Back", onSkip = state::back,
        ) {
            Panel {
                ChoiceRow(plan == Plan.HOURS, { state.plan = Plan.HOURS }) {
                    Text("My mornings and evenings", style = Type.strong, color = Mw.colors.text)
                    Note("${list(MY_HOURS.map(::windowText))}, every day")
                    DayTape(
                        stretches { inWindows(MY_HOURS, 1, it) }, null,
                        Modifier.padding(top = 8.dp).clearAndSetSemantics {}, height = 20.dp,
                    )
                }
                Divide(52.dp)
                ChoiceRow(plan == Plan.ALWAYS, { state.plan = Plan.ALWAYS }) {
                    Text("Always", style = Type.strong, color = Mw.colors.text)
                    Note("Open only when you check in and get a pass")
                }
                Divide(52.dp)
                ChoiceRow(plan == Plan.LIMIT, { state.plan = Plan.LIMIT }) {
                    Text("After a daily limit", style = Type.strong, color = Mw.colors.text)
                    Note("Open until the minutes are used, then closed until midnight")
                }
            }
            if (plan == Plan.LIMIT) {
                TapePull(state.limit, { state.limit = it }, 1..180, "Daily limit", Modifier.padding(top = 24.dp), tag = "a day")
            }
            Note("You can change hours, days and limits later in Rules.", Modifier.padding(top = 16.dp))
        }

        else -> {
            val access = rememberAccess()
            StepPage(
                step, "Let Minwise close them", null,
                next = if (access.service) "Done" else "Finish without it", quiet = !access.service, onNext = state::finish, skip = "Back", onSkip = state::back,
            ) {
                Text(
                    "Android calls this accessibility access. With it Minwise sees which app is in front, and in the apps you chose it looks for the feed " +
                        "by the names of the parts on screen. It does not read or keep your messages, what you type or your passwords, and nothing about your screen leaves this phone.",
                    Modifier.padding(bottom = 20.dp), style = Type.body, color = Mw.colors.text,
                )
                AccessList(access)
            }
        }
    }
}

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
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground)
        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding()) {
        val wide = maxWidth >= 560.dp && maxHeight < 520.dp
        val tight = maxHeight < 560.dp && !wide
        val hero: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.background(c.case).padding(16.dp)) {
                Row(
                    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Step ${step + 1} of ${SetupState.STEPS}" },
                    Arrangement.spacedBy(4.dp),
                ) {
                    repeat(SetupState.STEPS) {
                        Box(Modifier.weight(1f).height(3.dp).background(if (it <= step) c.faceInk else c.faceMuted.copy(alpha = .28f), Mw.tape))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = if (tight) Type.title else Type.head, color = c.faceInk)
                    if (!wide && (step != 0 || tight)) Case(true, Modifier.width(56.dp))
                }
                if (about != null) Text(about, Modifier.padding(top = 8.dp), style = Type.body, color = c.faceMuted)
                if (step == 0 && !tight) HeroCase(Modifier.align(Alignment.End).width(if (wide) 130.dp else 188.dp).padding(top = 8.dp))
                else if (wide) Case(true, Modifier.align(Alignment.End).width(65.dp).padding(top = 8.dp))
                Engraving(Modifier.padding(top = 12.dp), onFace = true)
            }
        }
        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    content = content,
                )
                Divide(0.dp)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    QuietButton(skip, onSkip)
                    if (quiet) LineButton(next, onNext, Modifier.weight(1f)) else MainButton(next, onNext, Modifier.weight(1f), enabled = enabled)
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                hero(Modifier.width(284.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                controls(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxSize()) {
                hero(Modifier.fillMaxWidth().clip(Mw.panel))
                controls(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}
