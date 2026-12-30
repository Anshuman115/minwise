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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.minwise.access.AccessList
import app.minwise.access.rememberAccess
import app.minwise.data.list
import app.minwise.data.span
import app.minwise.data.windowText
import app.minwise.engine.MY_HOURS
import app.minwise.engine.inWindows
import app.minwise.engine.stretches
import app.minwise.kit.AppPicker
import app.minwise.kit.ChoiceRow
import app.minwise.kit.Divide
import app.minwise.kit.GlassButton
import app.minwise.kit.HoursStrip
import app.minwise.kit.LineSlider
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Panel
import app.minwise.kit.Photo
import app.minwise.kit.QuietButton
import app.minwise.kit.Slide
import app.minwise.kit.Type
import app.minwise.kit.WIDTH
import app.minwise.kit.photo
import app.minwise.kit.rememberPhoto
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
                    Text("My mornings and evenings", style = Type.row, color = Mw.colors.text)
                    Note("${list(MY_HOURS.map(::windowText))}, every day")
                    HoursStrip(stretches { inWindows(MY_HOURS, 1, it) }, Mw.colors.accent, Modifier.padding(top = 10.dp).clearAndSetSemantics {})
                }
                Divide(52.dp)
                ChoiceRow(plan == Plan.ALWAYS, { state.plan = Plan.ALWAYS }) {
                    Text("Always", style = Type.row, color = Mw.colors.text)
                    Note("Open only while you have a pass")
                }
                Divide(52.dp)
                ChoiceRow(plan == Plan.LIMIT, { state.plan = Plan.LIMIT }) {
                    Text("After a daily limit", style = Type.row, color = Mw.colors.text)
                    Note("Open until the minutes are used, then closed until midnight")
                }
            }
            if (plan == Plan.LIMIT) {
                Text("${span(state.limit)} a day", Modifier.padding(start = 16.dp, top = 24.dp), style = Type.word, color = Mw.colors.text)
                LineSlider(
                    Slide(state.limit, 1..180, "Daily limit", from = 1, step = { if (it >= 60) 5 else 1 }, state = { "${span(it)} a day" }) { state.limit = it },
                    Modifier.padding(horizontal = 16.dp),
                )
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
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground).imePadding()) {
        val wide = maxWidth >= 560.dp && maxHeight < 520.dp
        val tight = maxHeight < 560.dp && !wide
        val hero: @Composable (Modifier) -> Unit = { modifier ->
            // The mountains stand behind the title and end in the ground of the page.
            Column(modifier.photo(rememberPhoto(Photo.PEAK, isWide = !wide), cover = wide)) {
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = if (tight) 8.dp else 16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Step ${step + 1} of ${SetupState.STEPS}" },
                        Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(SetupState.STEPS) {
                            Box(Modifier.weight(1f).height(4.dp).background(if (it <= step) c.text else c.text.copy(alpha = .3f), Mw.control))
                        }
                    }
                    Text(
                        title, Modifier.padding(top = if (tight) 12.dp else 88.dp).semantics { heading() },
                        style = if (tight) Type.title else Type.head, color = c.text,
                    )
                    if (about != null) Text(about, Modifier.padding(top = 10.dp), style = Type.body, color = c.text)
                }
            }
        }
        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.navigationBarsPadding()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    content = content,
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    QuietButton(skip, onSkip)
                    if (quiet) GlassButton(next, onNext, Modifier.weight(1f)) else MainButton(next, onNext, Modifier.weight(1f), enabled = enabled)
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
                hero(Modifier.width(300.dp).fillMaxHeight())
                controls(Modifier.weight(1f).fillMaxHeight().statusBarsPadding())
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                hero(Modifier.fillMaxWidth())
                controls(Modifier.weight(1f).widthIn(max = WIDTH).fillMaxWidth())
            }
        }
    }
}
