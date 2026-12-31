package app.minwise.gate

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import app.minwise.engine.Keeper
import app.minwise.engine.Limits
import app.minwise.kit.CountDial
import app.minwise.kit.Dim
import app.minwise.kit.Ink
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Space
import app.minwise.kit.Type

/** What started a hold. Only the same one ends it. */
private enum class By { FINGER, KEY, READER }

/** A hold that counts minutes: nothing runs at rest, and the time comes from the clock of the phone. */
@Stable
class HoldCount(val first: Int, private val more: Int) {
    private var since = 0L
    private var by by mutableStateOf<By?>(null)
    private var heldMs by mutableLongStateOf(0L)

    /** Whether the last hold was let go before it earned anything. */
    var early by mutableStateOf(false)
        private set

    val running: Boolean get() = by != null
    internal val byReader: Boolean get() = by == By.READER
    val minutes: Int by derivedStateOf { minutesAt(heldMs) }

    /** The share of the way to the next minute. */
    val progress: Float get() = if (running) Keeper.holdProgress(heldMs / 1000.0, first, more).toFloat() else 0f

    private fun minutesAt(ms: Long) = Keeper.heldMinutes(ms / 1000.0, first, more)

    private fun start(source: By) {
        if (running) return
        since = SystemClock.elapsedRealtime()
        heldMs = 0
        early = false
        by = source
    }

    /** The minutes earned, or 0 when there is nothing to open. */
    private fun release(source: By): Int {
        if (by != source) return 0
        val earned = minutesAt(SystemClock.elapsedRealtime() - since)
        stop()
        early = earned == 0
        return earned
    }

    private fun cancel(source: By) {
        if (by == source) stop()
    }

    fun stop() {
        by = null
        heldMs = 0
    }

    /** Moves the count on with each frame while a hold runs. */
    internal suspend fun run() {
        while (running) withFrameMillis { heldMs = if (running) SystemClock.elapsedRealtime() - since else 0 }
    }

    /** Pointer, keys, focus and a screen reader, which cannot hold: its first click starts and its second one opens. */
    internal fun Modifier.holds(onOpen: () -> (Int) -> Unit): Modifier {
        fun open(source: By) {
            val earned = release(source)
            if (earned > 0) onOpen()(earned)
        }
        return semantics {
            role = Role.Button
            stateDescription = "Activate once to start the count and again to open"
            onClick(if (running) "open" else "start the count") {
                if (running) open(By.READER) else start(By.READER)
                true
            }
        }
            .onKeyEvent {
                if (it.key != Key.Enter && it.key != Key.NumPadEnter && it.key != Key.DirectionCenter && it.key != Key.Spacebar) {
                    return@onKeyEvent false
                }
                when {
                    // A key held down repeats. Only its first press counts.
                    it.type == KeyEventType.KeyDown -> if (it.nativeKeyEvent.repeatCount == 0) start(By.KEY)
                    it.nativeKeyEvent.isCanceled -> cancel(By.KEY)
                    else -> open(By.KEY)
                }
                true
            }
            .onFocusChanged { if (!it.isFocused) stop() }
            .focusable()
            .pointerInput(this@HoldCount) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    start(By.FINGER)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || change.isOutOfBounds(size, extendedTouchPadding)) break
                            val up = change.changedToUp()
                            // Or a finger that stirs would scroll the card and end the hold.
                            change.consume()
                            if (up) {
                                open(By.FINGER)
                                break
                            }
                        }
                    } finally {
                        cancel(By.FINGER)
                    }
                }
            }
    }
}

@Composable
fun rememberHoldCount(target: String, first: Int, more: Int): HoldCount {
    val count = remember(target, first, more) { HoldCount(first, more) }
    LaunchedEffect(count, count.running) { count.run() }
    // Another window, the shade or another app: nothing opens behind the user's back.
    val there = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(there) { if (!there) count.stop() }
    return count
}

/** The minutes earned so far, in the look of the dial. A screen reader hears each new one. */
@Composable
fun HoldDial(count: HoldCount) {
    val minutes = count.minutes
    val unit = if (minutes == 1) "minute" else "minutes"
    CountDial(
        minutes, Limits.MAX_PASS, unit, { count.progress },
        Modifier.clearAndSetSemantics {
            if (minutes > 0) {
                contentDescription = "$minutes $unit"
                liveRegion = LiveRegionMode.Polite
            }
        },
    )
}

@Composable
fun CountingHoldButton(count: HoldCount, onOpen: (Int) -> Unit) {
    val c = Mw.colors
    val open by rememberUpdatedState(onOpen)
    var focused by remember { mutableStateOf(false) }
    val minutes = count.minutes
    val text = when {
        !count.running -> "Hold to open"
        minutes > 0 -> "${if (count.byReader) "Open" else "Let go"} for $minutes min"
        count.byReader -> "Counting"
        else -> "Keep holding"
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().clip(Mw.pill).background(if (count.running) Ink.holdFill else c.press).heightIn(min = Dim.main)
                .then(if (focused) Modifier.border(Dim.line, c.text, Mw.pill) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .then(with(count) { Modifier.holds { open } })
                .padding(horizontal = Space.lg),
            Alignment.Center,
        ) { Text(text, style = Type.button, color = c.text, textAlign = TextAlign.Center) }
        Note(
            if (count.early) "Hold for ${count.first} seconds to get 1 minute." else "",
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, align = TextAlign.Center,
        )
    }
}
