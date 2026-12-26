package app.minwise.guard

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import app.minwise.BuildConfig
import app.minwise.data.AppData
import app.minwise.data.Store
import app.minwise.data.dayOf
import app.minwise.data.nextCheckFor
import app.minwise.data.opening
import app.minwise.data.opensAtFor
import app.minwise.data.runningSession
import app.minwise.data.targets
import app.minwise.data.usage
import app.minwise.data.verdictFor
import app.minwise.data.withUsage
import app.minwise.engine.Close
import app.minwise.gate.GateActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Watches which app is in front and closes what the rules close. The main thread only does cheap checks and stops at
 * once for apps no rule names. Reading a screen happens on a worker, and only while a feed is closed in the app in front.
 */
class GuardService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e -> Log.e(TAG, "A guard task failed", e) },
    )

    /** Asks the worker to look at the screen. Only the newest request matters. */
    private val looks = Channel<Unit>(Channel.CONFLATED)
    private val pager = PagerWatch()
    private lateinit var covers: Covers
    private lateinit var power: PowerManager

    /** Packages by window, so finding the app in front asks no other process. */
    private val owners = object : LinkedHashMap<Int, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>?) = size > 32
    }

    private var front: String? = null
    private var countedAt = 0L

    /** True while a feed of the app in front is closed. Read by the worker. */
    @Volatile
    private var watched: String? = null

    /** The notification shade or another system window has the focus and must not be covered. */
    private var shaded = false
    private var gateAskedAt = 0L
    private var lastData: AppData? = null

    private val check = Runnable { contained("check") { judge() } }
    private val save = Runnable { contained("usage") { count(); planSave() } }
    private val gateLate = Runnable { contained("late gate") { onGateLate() } }

    private val system = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = contained("system") {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> enter(null)
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> findFront()
                else -> judge()
            }
        }
    }

    override fun onServiceConnected() {
        power = getSystemService(PowerManager::class.java)
        makeCovers()
        ContextCompat.registerReceiver(
            this, system,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            Store.data.collect { data ->
                contained("store") {
                    val old = lastData
                    lastData = data
                    if (old == null || old.rules !== data.rules || old.live !== data.live) judge()
                }
            }
        }
        scope.launch(Dispatchers.Default) { readScreens() }
        running.value = true
        contained("connect") { findFront() }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        if (!running.value) return
        running.value = false
        contained("stop") {
            count()
            main.removeCallbacksAndMessages(null)
            covers.hide()
            covers.liftCurtain()
            unregisterReceiver(system)
        }
        scope.cancel()
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        contained("configuration") {
            // The covers read their colours once, so a change of theme or font size builds new ones.
            if (newConfig.look() != look) {
                covers.hide()
                covers.liftCurtain()
                makeCovers()
            }
            look()
        }
    }

    private var look: List<Any> = emptyList()

    private fun makeCovers() {
        look = resources.configuration.look()
        covers = Covers(this) { contained("check in") { front?.let { openGate(it) } } }
    }

    private fun look() {
        if (watched != null) looks.trySend(Unit)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = contained("event") {
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (isWatched(event)) {
                if (event.className?.endsWith("Pager") == true) {
                    pager.onScroll(event.fromIndex, event.toIndex, event.scrollDeltaY, SystemClock.uptimeMillis())
                }
                look()
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> if (isWatched(event)) look()
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val app = event.packageName?.toString()
                if (app != null && event.windowId >= 0) owners[event.windowId] = app
                findFront()
                look()
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                findFront()
                look()
            }
            else -> Unit
        }
    }

    private fun isWatched(event: AccessibilityEvent): Boolean {
        val app = watched ?: return false
        return event.packageName?.contentEquals(app) == true
    }

    /** Works out which app the user is in. The keyboard, the shade and Minwise's own overlays do not change it. */
    private fun findFront() {
        if (!power.isInteractive) return
        var app: AccessibilityWindowInfo? = null
        var systemFocus = false
        for (window in windows) {
            if (window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                if (window.isFocused || (app == null && window.isActive)) app = window
            } else if (window.type == AccessibilityWindowInfo.TYPE_SYSTEM && window.isFocused) {
                systemFocus = true
            }
        }
        shaded = systemFocus
        if (systemFocus) covers.hide()
        val id = app?.id ?: return
        val owner = owners[id]
        if (owner != null) {
            enter(owner)
            return
        }
        scope.launch {
            val found = withContext(Dispatchers.Default) { app.root?.packageName?.toString() } ?: return@launch
            owners[id] = found
            findFront()
        }
    }

    private fun enter(app: String?) {
        if (app == front) return
        count()
        front = app
        countedAt = SystemClock.elapsedRealtime()
        pager.forget()
        main.removeCallbacks(gateLate)
        gateAskedAt = 0
        // The curtain has hidden the closed app until this moment, when the Gate or another app is on top of it.
        covers.liftCurtain()
        judge()
        if (app != null && app in Store.now.targets) {
            planSave()
            scope.launch {
                Usage.refresh(this@GuardService, 1)
                if (front == app) countedAt = SystemClock.elapsedRealtime()
                judge()
            }
        }
    }

    private fun closed(app: String) = Store.now.verdictFor(app, System.currentTimeMillis()).close == Close.ALL

    /** Applies the verdict for the app in front and sets the timer for the next moment it can change. */
    private fun judge() {
        main.removeCallbacks(check)
        val app = front
        val data = Store.now
        val now = System.currentTimeMillis()
        if (app == null || (app !in data.targets && data.runningSession(now)?.targets?.contains(app) != true)) {
            watched = null
            covers.hide()
            return
        }
        val used = usageNow(data, app, now)
        data.nextCheckFor(app, now, used)?.let { main.postDelayed(check, it) }
        when (data.verdictFor(app, now, used).close) {
            Close.ALL -> {
                watched = null
                covers.hide()
                openGate(app)
            }
            Close.FEEDS -> {
                watched = app
                look()
            }
            Close.NONE -> {
                watched = null
                covers.hide()
            }
        }
    }

    /** Saved seconds of today plus the ones since. */
    private fun usageNow(data: AppData, app: String, now: Long): Map<String, Int> {
        val saved = data.usage(dayOf(now))
        val since = ((SystemClock.elapsedRealtime() - countedAt) / 1000).toInt()
        return if (since <= 0) saved else saved + (app to (saved[app] ?: 0) + since)
    }

    private fun count() {
        val app = front ?: return
        val now = SystemClock.elapsedRealtime()
        val seconds = ((now - countedAt) / 1000).toInt()
        if (seconds <= 0) return
        countedAt += seconds * 1000L
        if (app in Store.now.targets) Store.update { it.withUsage(dayOf(System.currentTimeMillis()), app, seconds) }
    }

    private fun planSave() {
        main.removeCallbacks(save)
        if (front?.let { it in Store.now.targets } == true) main.postDelayed(save, SAVE_MS)
    }

    // The Gate

    private fun openGate(app: String) {
        val now = SystemClock.uptimeMillis()
        if (gateAskedAt != 0L && now - gateAskedAt < GATE_MS) return
        gateAskedAt = now
        if (closed(app)) covers.dropCurtain()
        startActivity(GateActivity.over(this, app))
        main.removeCallbacks(gateLate)
        main.postDelayed(gateLate, GATE_MS)
    }

    /** The Gate did not come up over a closed app. Going Home still keeps the promise. */
    private fun onGateLate() {
        gateAskedAt = 0
        val app = front
        if (app != null && closed(app)) performGlobalAction(GLOBAL_ACTION_HOME)
        covers.liftCurtain()
    }

    // Feeds

    private suspend fun readScreens() {
        val reader = SnapReader()
        while (true) {
            looks.receive()
            contained("screen") { read(reader) }
            // Animations end without a last event, so one more look follows once the screen has been quiet.
            while (withTimeoutOrNull(QUIET_MS) { looks.receive() } != null) contained("screen") { read(reader) }
            contained("screen") { read(reader) }
        }
    }

    private suspend fun read(reader: SnapReader) {
        val app = watched ?: return
        val began = SystemClock.elapsedRealtimeNanos()
        val root = rootNow()
        if (root == null || root.packageName?.contentEquals(app) != true) {
            withContext(Dispatchers.Main) { if (watched == app) covers.hide() }
            return
        }
        val snap = reader.read(app, root)
        val screen = snap.box
        val now = SystemClock.uptimeMillis()
        val player = playerOn(app, snap, screen)
        val moved = pager.onScreen(player, now)
        val surface = surfaceOf(app, snap, screen, moved)
        if (BuildConfig.DEBUG) {
            val ms = (SystemClock.elapsedRealtimeNanos() - began) / 1_000_000f
            Log.d(TAG, "read ${reader.count} nodes in $ms ms: $player ${surface?.name} ${surface?.box}")
        }
        withContext(Dispatchers.Main) { contained("cover") { apply(app, surface) } }
    }

    private fun rootNow(): AccessibilityNodeInfo? =
        if (Build.VERSION.SDK_INT >= 33) getRootInActiveWindow(AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_HYBRID)
        else rootInActiveWindow

    private fun apply(app: String, surface: Surface?) {
        if (watched != app || shaded) return
        if (surface == null) {
            covers.hide()
            return
        }
        if (surface.action == Do.BACK) {
            covers.hide()
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }
        val now = System.currentTimeMillis()
        val opens = Store.now.opensAtFor(app, now, usageNow(Store.now, app, now))
        covers.show("${surface.name} is closed.", opens?.let { "Opens ${opening(it, now)}." }, surface.box, silence = surface.video)
    }

    private inline fun contained(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // One failing feature must not take the service down with it.
            Log.e(TAG, "Failed: $what", e)
        }
    }

    companion object {
        private const val TAG = "MinwiseGuard"
        private const val SAVE_MS = 30_000L
        private const val GATE_MS = 1_500L
        private const val QUIET_MS = 300L

        private val running = MutableStateFlow(false)

        /** Whether the service is connected right now. */
        val isRunning: StateFlow<Boolean> = running.asStateFlow()
    }
}
