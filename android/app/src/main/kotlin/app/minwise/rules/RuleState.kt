package app.minwise.rules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.minwise.data.FeedApp
import app.minwise.data.Store
import app.minwise.data.list
import app.minwise.data.withRule
import app.minwise.engine.Close
import app.minwise.engine.MY_HOURS
import app.minwise.engine.Rule
import app.minwise.engine.WEEK
import app.minwise.engine.When
import app.minwise.engine.Window
import java.util.UUID
import kotlinx.serialization.json.Json

class RuleState(private val start: Rule, draft: Rule = start) {
    var draft by mutableStateOf(draft)

    val isChanged: Boolean get() = draft != start

    val missing: String?
        get() = when {
            draft.targets.isEmpty() -> "Choose at least one app."
            draft.timing != When.ALWAYS && draft.windows.isEmpty() -> "Add hours, or choose Always."
            draft.timing != When.ALWAYS && draft.windows.any { it.days.isEmpty() } -> "Choose at least one day for each set of hours."
            else -> null
        }

    val wholeApps: List<String> get() = if (draft.close == Close.FEEDS) draft.targets.filter { FeedApp.of(it) == null } else emptyList()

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

    fun save(nameOf: (String) -> String) {
        val done = draft.copy(name = draft.name.trim().ifEmpty { list(draft.targets.map(nameOf), 2) })
        Store.update { it.withRule(done) }
    }

    companion object {
        fun of(saved: Rule?) = RuleState(saved ?: Rule(id = UUID.randomUUID().toString()))

        val Saver: Saver<RuleState, Any> = listSaver(
            save = { listOf(Json.encodeToString(Rule.serializer(), it.start), Json.encodeToString(Rule.serializer(), it.draft)) },
            restore = { RuleState(Json.decodeFromString(it[0]), Json.decodeFromString(it[1])) },
        )
    }
}

object Rules {
    fun setOn(id: String, on: Boolean) = Store.update { d -> d.copy(rules = d.rules.map { if (it.id == id) it.copy(on = on) else it }) }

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
