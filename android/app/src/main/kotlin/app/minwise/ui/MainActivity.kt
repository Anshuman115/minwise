package app.minwise.ui

import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.minwise.data.Store
import app.minwise.data.runningSession
import app.minwise.data.use24Hours
import app.minwise.engine.Rule
import app.minwise.guard.Usage
import app.minwise.state.Rules
import app.minwise.state.SessionView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Counts up when a notification asks for the Focus place. */
    private val focusAsked = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        setContent { MinwiseTheme { Home(focusAsked.intValue) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    override fun onResume() {
        super.onResume()
        use24Hours = DateFormat.is24HourFormat(this)
    }

    private fun take(intent: Intent?) {
        if (intent?.action == OPEN_FOCUS) focusAsked.intValue++
    }

    companion object {
        const val OPEN_FOCUS = "app.minwise.FOCUS"
    }
}

private enum class Place(val title: String, val icon: () -> ImageVector) {
    TODAY("Today", { Icons.Today }),
    RULES("Rules", { Icons.Rules }),
    FOCUS("Focus", { Icons.Focus }),
    KEEPER("Keeper", { Icons.Keeper }),
}

/** Pages over the four places, kept as text so they survive the process. */
private const val SETTINGS = "settings"
private const val NEW_RULE = "rule:"

@Composable
private fun Home(focusAsked: Int) {
    val data by Store.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var place by rememberSaveable {
        mutableStateOf(if (data.runningSession(System.currentTimeMillis()) != null) Place.FOCUS else Place.TODAY)
    }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    val snacks = remember { SnackbarHostState() }

    LaunchedEffect(focusAsked) {
        if (focusAsked > 0) {
            place = Place.FOCUS
            page = null
        }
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
        RunningSession(session, onLeave = { place = Place.TODAY })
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
                Places(place, { place = it }) {
                    when (it) {
                        Place.TODAY -> TodayScreen(data, { page = SETTINGS }, { place = Place.RULES })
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
                        RuleEditor(data.rules.find { it.id == id }, back, onDelete = { rule ->
                            page = null
                            deleteRule(rule, scope, snacks)
                        })
                    }
                }
            }
        }
        SnackbarHost(snacks, Modifier.align(Alignment.BottomCenter).imePadding().graphicsLayer { translationY = -80.dp.toPx() }) { snack ->
            val c = Mw.colors
            Row(Modifier.padding(horizontal = 16.dp).background(c.case, Mw.control).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(snack.visuals.message, Modifier.weight(1f), style = Type.label, color = c.faceInk)
                snack.visuals.actionLabel?.let { QuietButton(it, snack::performAction, color = c.faceInk) }
            }
        }
    }
}

/** Takes the rule out and offers to put it back where it was. */
private fun deleteRule(rule: Rule, scope: CoroutineScope, snacks: SnackbarHostState) {
    val deleted = Rules.delete(rule.id) ?: return
    scope.launch {
        val name = deleted.rule.name.ifBlank { "Rule" }
        if (snacks.showSnackbar("$name deleted.", "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) deleted.restore()
    }
}

/** A page that shrinks under the finger during a back gesture. */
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
            translationX = 24.dp.toPx() * pulled.value
            shape = Mw.panel
            clip = pulled.value > 0f
        },
    ) { content(onBack) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Places(place: Place, onPlace: (Place) -> Unit, content: @Composable (Place) -> Unit) {
    val holder = rememberSaveableStateHolder()
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val c = Mw.colors
    PredictiveBackHandler(place != Place.TODAY) { events ->
        events.collect {}
        onPlace(Place.TODAY)
    }
    val body: @Composable () -> Unit = { holder.SaveableStateProvider(place.name) { content(place) } }
    if (width >= 600.dp) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().fillMaxHeight().width(76.dp).background(c.case).selectableGroup(),
                verticalArrangement = Arrangement.Center,
            ) {
                Place.entries.forEach { destination ->
                    Destination(destination, destination == place, { onPlace(destination) }, Modifier.fillMaxWidth())
                }
            }
            Box(Modifier.weight(1f)) { body() }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { body() }
            // Keep system contrast on the enamel below the chassis and move the keyboard into the bar's space.
            if (!WindowInsets.isImeVisible) Row(Modifier.navigationBarsPadding().fillMaxWidth().background(c.case).selectableGroup()) {
                Place.entries.forEach { destination ->
                    Destination(destination, destination == place, { onPlace(destination) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Destination(place: Place, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = Mw.colors
    val ink = if (selected) c.faceInk else c.faceMuted
    Column(
        modifier.background(if (selected) androidx.compose.ui.graphics.Color(0xFF3D4136) else c.case)
            .drawBehind {
                if (selected) drawLine(ink, Offset(12.dp.toPx(), .5f), Offset(size.width - 12.dp.toPx(), .5f), 2.dp.toPx())
                drawLine(c.faceMuted.copy(alpha = .25f), Offset(size.width - .5f, 9.dp.toPx()), Offset(size.width - .5f, size.height - 9.dp.toPx()), 1f)
            }
            .selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(place.icon(), null, Modifier.size(18.dp), tint = ink)
        Text(place.title, style = Type.label, color = ink, textAlign = TextAlign.Center)
    }
}
