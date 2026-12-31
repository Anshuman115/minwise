package app.minwise.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.minwise.data.Store
import app.minwise.engine.Close
import app.minwise.engine.Limits
import app.minwise.engine.Rule
import app.minwise.engine.WORK_HOURS
import app.minwise.engine.When
import java.util.UUID

class SetupState private constructor(step: Int, apps: List<String>, close: Close, plan: Plan, limit: Int) {
    constructor() : this(0, emptyList(), Close.FEEDS, Plan.HOURS, Limits.LIMIT)

    enum class Plan(val title: String) { HOURS("Work hours"), ALWAYS("Always"), LIMIT("Daily limit") }

    var step by mutableIntStateOf(step)
        private set
    var apps by mutableStateOf(apps)
    var close by mutableStateOf(close)
    var plan by mutableStateOf(plan)
    var limit by mutableIntStateOf(limit)

    /** Both name the page they are pressed on, so a second tap before the next page is drawn does not count for that one. */
    fun back(from: Int) {
        if (step == from) step--
    }

    fun next(from: Int) {
        if (step != from) return
        if (step == 1) saveRule()
        step++
    }

    fun finish() = Store.update { it.copy(setupDone = true) }

    /** Also takes back the rule, which is there after going on and back again. */
    fun skip() = Store.update { it.copy(setupDone = true, rules = emptyList()) }

    private fun saveRule() {
        val rule = Rule(
            id = UUID.randomUUID().toString(),
            name = plan.title,
            targets = apps,
            close = close,
            timing = if (plan == Plan.HOURS) When.DURING else When.ALWAYS,
            windows = if (plan == Plan.HOURS) listOf(WORK_HOURS) else emptyList(),
            limitMin = if (plan == Plan.LIMIT) limit else null,
        )
        // Going back and forward again changes the rule, it does not add another. Nothing else makes rules before setup is done.
        Store.update { it.copy(rules = listOf(rule)) }
    }

    companion object {
        const val STEPS = 3

        val Saver: Saver<SetupState, Any> = listSaver(
            save = { listOf(it.step, ArrayList(it.apps), it.close.name, it.plan.name, it.limit) },
            restore = {
                @Suppress("UNCHECKED_CAST")
                SetupState(it[0] as Int, it[1] as List<String>, Close.valueOf(it[2] as String), Plan.valueOf(it[3] as String), it[4] as Int)
            },
        )
    }
}
