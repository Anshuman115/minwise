package app.minwise.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.minwise.data.AppData
import app.minwise.data.FEED_APPS
import app.minwise.data.Store
import app.minwise.data.WEEK
import app.minwise.data.list
import app.minwise.engine.Close
import app.minwise.engine.Rule
import app.minwise.engine.When
import app.minwise.engine.Window
import app.minwise.engine.scheduled
import kotlinx.serialization.json.Json
import java.util.UUID

/** 09:30 to 11:00, 19:15 to 23:00 and 23:45 to 03:00, every day. */
val MY_HOURS = listOf(Window(WEEK, 570, 660), Window(WEEK, 1155, 1380), Window(WEEK, 1425, 180))

/** A rule while it is edited. Nothing is stored before [save]. */
class RuleState(private val start: Rule, draft: Rule = start) {
    var draft by mutableStateOf(draft)

    val isChanged: Boolean get() = draft != start

    /** What still has to be filled in, as a sentence, or null when the rule can be saved. */
    val missing: String?
        get() = when {
            draft.targets.isEmpty() -> "Choose at least one app."
            draft.timing != When.ALWAYS && draft.windows.isEmpty() -> "Add hours, or choose Always."
            draft.timing != When.ALWAYS && draft.windows.any { it.days.isEmpty() } -> "Choose at least one day for each set of hours."
            else -> null
        }

    /** Apps that "only feeds" still closes entirely, because Minwise cannot tell their feeds apart. */
    val wholeApps: List<String> get() = if (draft.close == Close.FEEDS) draft.targets.filter { it !in FEED_APPS } else emptyList()

    fun setTiming(timing: When) {
        val windows = if (timing != When.ALWAYS && draft.windows.isEmpty()) listOf(Window(WEEK, 1200, 1380)) else draft.windows
        draft = draft.copy(timing = timing, windows = windows)
    }

    fun setWindow(index: Int, window: Window) {
        draft = draft.copy(windows = draft.windows.mapIndexed { i, old -> if (i == index) window else old })
    }

    fun addWindow() {
        draft = draft.copy(windows = draft.windows + Window(WEEK, 720, 780))
    }

    fun removeWindow(index: Int) {
        draft = draft.copy(windows = draft.windows.filterIndexed { i, _ -> i != index })
    }

    fun useMyHours() {
        draft = draft.copy(windows = MY_HOURS)
    }

    fun setLimited(on: Boolean) {
        draft = draft.copy(limitMin = if (on) 30 else null)
    }

    /** The closed hours of each day, Monday first. */
    fun closedByDay(): List<Pair<Int, List<Stretch>>> = WEEK.map { day -> day to stretches { draft.scheduled(day, it) } }

    /** Stores the rule. One without a name is named after its apps. */
    fun save(nameOf: (String) -> String) {
        val done = draft.copy(name = draft.name.trim().ifEmpty { list(draft.targets.map(nameOf), 2) })
        Store.update { it.withRule(done) }
    }

    companion object {
        /** Edits [saved], or a new rule when there is none. */
        fun of(saved: Rule?) = RuleState(saved ?: Rule(id = UUID.randomUUID().toString()))

        val Saver: Saver<RuleState, Any> = listSaver(
            save = { listOf(Json.encodeToString(Rule.serializer(), it.start), Json.encodeToString(Rule.serializer(), it.draft)) },
            restore = { RuleState(Json.decodeFromString(it[0]), Json.decodeFromString(it[1])) },
        )
    }
}

/** Replaces the rule with the same id, or adds it. */
fun AppData.withRule(rule: Rule): AppData =
    copy(rules = if (rules.any { it.id == rule.id }) rules.map { if (it.id == rule.id) rule else it } else rules + rule)

object Rules {
    fun setOn(id: String, on: Boolean) = Store.update { d -> d.copy(rules = d.rules.map { if (it.id == id) it.copy(on = on) else it }) }

    /** A rule that was deleted, and where it was, for Undo. */
    class Deleted(val rule: Rule, private val index: Int) {
        fun restore() = Store.update { d ->
            if (d.rules.any { it.id == rule.id }) d
            else d.copy(rules = d.rules.toMutableList().apply { add(index.coerceAtMost(size), rule) })
        }
    }

    fun delete(id: String): Deleted? {
        val index = Store.now.rules.indexOfFirst { it.id == id }
        if (index < 0) return null
        val rule = Store.now.rules[index]
        Store.update { d -> d.copy(rules = d.rules.filter { it.id != id }) }
        return Deleted(rule, index)
    }
}
