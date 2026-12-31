package app.minwise.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color.TRANSPARENT
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.minwise.data.Store
import app.minwise.data.runningSession
import app.minwise.engine.Rule
import app.minwise.focus.FocusScreen
import app.minwise.focus.RunningSession
import app.minwise.focus.SessionView
import app.minwise.guard.Usage
import app.minwise.keeper.KeeperScreen
import app.minwise.kit.Dim
import app.minwise.kit.IconSize
import app.minwise.kit.Icons
import app.minwise.kit.LocalBarSpace
import app.minwise.kit.LocalRailSpace
import app.minwise.kit.Look
import app.minwise.kit.MinwiseTheme
import app.minwise.kit.Mw
import app.minwise.kit.QuietButton
import app.minwise.kit.Space
import app.minwise.kit.Tokens
import app.minwise.kit.Type
import app.minwise.rules.RuleEditor
import app.minwise.rules.Rules
import app.minwise.rules.RulesScreen
import app.minwise.settings.SettingsScreen
import app.minwise.setup.FirstRun
import app.minwise.today.TodayScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** The place another part of the app asked for. A new one each time, so asking twice works. */
    private var asked by mutableStateOf<Asked?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        setContent { MinwiseTheme { Home(asked) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        when (intent?.action) {
            OPEN_FOCUS -> asked = Asked(Place.FOCUS)
            OPEN_TODAY -> asked = Asked(Place.TODAY)
        }
    }

    companion object {
        private const val OPEN_FOCUS = "app.minwise.FOCUS"
        private const val OPEN_TODAY = "app.minwise.TODAY"

        fun atFocus(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(OPEN_FOCUS)
        fun atToday(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(OPEN_TODAY)
    }
}

private enum class Place(val title: String, val look: Tokens, val icon: () -> ImageVector) {
    TODAY("Today", Look.today, { Icons.Today }),
    RULES("Rules", Look.rules, { Icons.Rules }),
    FOCUS("Focus", Look.focus, { Icons.Focus }),
    KEEPER("Keeper", Look.keeper, { Icons.Keeper }),
}

private class Asked(val place: Place)

private const val SETTINGS = "settings"
private const val NEW_RULE = "rule:"

@Composable
private fun Home(asked: Asked?) {
    val data by Store.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var place by rememberSaveable {
        mutableStateOf(if (data.runningSession(System.currentTimeMillis()) != null) Place.FOCUS else Place.TODAY)
    }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    val snacks = remember { SnackbarHostState() }

    LaunchedEffect(asked) {
        if (asked != null) {
            place = asked.place
            page = null
        }
    }
    val unsaved by Store.unsaved.collectAsStateWithLifecycle()
    LaunchedEffect(unsaved) {
        if (unsaved == 0) return@LaunchedEffect
        val answer = snacks.showSnackbar("Your last change is not stored yet. Your phone may be full.", "Try again", duration = SnackbarDuration.Indefinite)
        if (answer == SnackbarResult.ActionPerformed) Store.saveAgain()
    }
    LifecycleResumeEffect(Unit) {
        SessionView.settle()
        val job = scope.launch { Usage.refresh(context, 7) }
        onPauseOrDispose { job.cancel() }
    }

    if (!data.setupDone) {
        FirstRun()
        return
    }
    val session = data.runningSession(System.currentTimeMillis())
    if (session != null && place == Place.FOCUS && page == null) {
        MinwiseTheme(Look.focus) { RunningSession(session, onLeave = { place = Place.TODAY }) }
        return
    }

    Box(Modifier.fillMaxSize().background(Mw.colors.ground)) {
        AnimatedContent(
            page,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally(Mw.quick()) { it / 8 } + fadeIn(Mw.quick())) togetherWith fadeOut(Mw.quick())
                } else {
                    fadeIn(Mw.quick()) togetherWith (slideOutHorizontally(Mw.quick()) { it / 8 } + fadeOut(Mw.quick()))
                }
            },
            label = "page",
        ) { shown ->
            if (shown == null) {
                Places(place, { place = it }, onNewRule = { page = NEW_RULE }) {
                    when (it) {
                        Place.TODAY -> TodayScreen(data, { page = SETTINGS }, { page = NEW_RULE })
                        Place.RULES -> RulesScreen(
                            data, { page = SETTINGS },
                            onOpen = { id -> page = NEW_RULE + id.orEmpty() },
                        )
                        Place.FOCUS -> FocusScreen(data, { page = SETTINGS })
                        Place.KEEPER -> KeeperScreen(data, { page = SETTINGS })
                    }
                }
            } else {
                BackFrame(onBack = { page = null }) { back ->
                    if (shown == SETTINGS) {
                        SettingsScreen(data, back)
                    } else {
                        val id = shown.removePrefix(NEW_RULE)
                        MinwiseTheme(Look.rules) {
                            RuleEditor(data.rules.find { it.id == id }, back, onDelete = { rule ->
                                page = null
                                deleteRule(rule, scope, snacks)
                            })
                        }
                    }
                }
            }
        }
        SnackbarHost(snacks, Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = Space.x5)) { snack ->
            val c = Mw.colors
            Row(
                Modifier.padding(horizontal = Space.xl).background(place.look.bar, Mw.pill).padding(start = Space.xl, end = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(snack.visuals.message, Modifier.weight(1f), style = Type.label, color = c.text)
                snack.visuals.actionLabel?.let { QuietButton(it, snack::performAction, color = c.text) }
            }
        }
    }
}

private fun deleteRule(rule: Rule, scope: CoroutineScope, snacks: SnackbarHostState) {
    val deleted = Rules.delete(rule.id) ?: return
    scope.launch {
        val name = deleted.rule.name.ifBlank { "Rule" }
        if (snacks.showSnackbar("$name deleted.", "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) deleted.restore()
    }
}

@Composable
private fun BackFrame(onBack: () -> Unit, content: @Composable (() -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val pulled = remember { Animatable(0f) }
    PredictiveBackHandler { events ->
        try {
            events.collect { pulled.snapTo(it.progress) }
            onBack()
        } catch (e: CancellationException) {
            scope.launch { pulled.animateTo(0f, Mw.quick()) }
            throw e
        }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val scale = 1f - 0.08f * pulled.value
            scaleX = scale
            scaleY = scale
            translationX = Space.xl.toPx() * pulled.value
            shape = Mw.card
            clip = pulled.value > 0f
        },
    ) { content(onBack) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Places(place: Place, onPlace: (Place) -> Unit, onNewRule: () -> Unit, content: @Composable (Place) -> Unit) {
    val holder = rememberSaveableStateHolder()
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    PredictiveBackHandler(place != Place.TODAY) { events ->
        events.collect {}
        onPlace(Place.TODAY)
    }
    val body: @Composable () -> Unit = { holder.SaveableStateProvider(place.name) { content(place) } }
    val canAdd = place == Place.TODAY || place == Place.RULES
    MinwiseTheme(place.look) {
        if (width >= Dim.wide) {
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalRailSpace provides Space.x5) { body() }
                Column(
                    Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(start = Space.md),
                    Arrangement.spacedBy(Space.md), Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.clip(Mw.pill).background(Mw.colors.floating).padding(Space.sm).selectableGroup(), Arrangement.spacedBy(Space.xxs)) {
                        Place.entries.forEach { Destination(it, it == place, { onPlace(it) }, Modifier.width(Dim.place)) }
                    }
                    if (canAdd) NewRule(onNewRule, Modifier.size(Dim.main))
                }
            }
        } else {
            // The bar floats over the page, which leaves as much room under its last row as the bar takes.
            var bar by remember { mutableIntStateOf(0) }
            val typing = WindowInsets.isImeVisible
            val space = if (typing) Space.none else with(LocalDensity.current) { bar.toDp() }
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalBarSpace provides space) { body() }
                if (!typing) Row(
                    Modifier.align(Alignment.BottomCenter).onSizeChanged { bar = it.height }.navigationBarsPadding()
                        .padding(start = Space.lg, end = Space.lg, bottom = Space.md).widthIn(max = Dim.card).fillMaxWidth().height(IntrinsicSize.Min),
                    if (canAdd) Arrangement.SpaceBetween else Arrangement.Center, Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f, fill = false).widthIn(max = Dim.nav).clip(Mw.pill).background(Mw.colors.floating)
                            .padding(Space.sm).selectableGroup(),
                        Arrangement.spacedBy(Space.xxs),
                    ) {
                        Place.entries.forEach { Destination(it, it == place, { onPlace(it) }, Modifier.weight(1f)) }
                    }
                    if (canAdd) NewRule(onNewRule, Modifier.padding(start = Space.md).fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
                }
            }
        }
    }
}

@Composable
private fun NewRule(onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier.clip(CircleShape).background(Mw.colors.floating).clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Icon(Icons.Plus, "New rule", Modifier.size(IconSize.lg), tint = Mw.colors.text) }
}

@Composable
private fun Destination(place: Place, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = Mw.colors
    val ink = if (selected) c.onFill else c.text
    Column(
        modifier.clip(Mw.pill).background(if (selected) c.fill else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = Dim.control).padding(vertical = Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xxs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(place.icon(), null, Modifier.size(IconSize.lg), tint = ink)
        // Four names share the bar, so they grow only a little with the text size of the system.
        val size = with(LocalDensity.current) { min(Type.tiny.fontSize.toDp(), Type.small.fontSize.value.dp).toSp() }
        Text(place.title, style = Type.tiny.copy(fontSize = size), color = ink, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
    }
}
