package app.minwise.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.minwise.data.Store
import app.minwise.engine.Close
import app.minwise.engine.Rule
import app.minwise.engine.When
import java.util.UUID

/** The first run: apps, then when they close, then access. */
class SetupState private constructor(private val ruleId: String, step: Int, apps: List<String>, plan: Plan, limit: Int) {
    constructor() : this(UUID.randomUUID().toString(), 0, emptyList(), Plan.HOURS, 30)

    enum class Plan(val title: String) { HOURS("Mornings and evenings"), ALWAYS("Always"), LIMIT("Daily limit") }

    var step by mutableIntStateOf(step)
        private set
    var apps by mutableStateOf(apps)
    var plan by mutableStateOf(plan)
    var limit by mutableIntStateOf(limit)

    fun back() {
        step--
    }

    fun next() {
        if (step == 1) saveRule()
        step++
    }

    /** Ends the first run, finished or skipped. */
    fun finish() = Store.update { it.copy(setupDone = true) }

    private fun saveRule() {
        val rule = Rule(
            id = ruleId,
            name = plan.title,
            targets = apps,
            close = Close.FEEDS,
            timing = if (plan == Plan.HOURS) When.DURING else When.ALWAYS,
            windows = if (plan == Plan.HOURS) MY_HOURS else emptyList(),
            limitMin = if (plan == Plan.LIMIT) limit else null,
        )
        // Going back and forward again changes the rule, it does not add another.
        Store.update { it.withRule(rule) }
    }

    companion object {
        const val STEPS = 3

        val Saver: Saver<SetupState, Any> = listSaver(
            save = { listOf(it.ruleId, it.step, ArrayList(it.apps), it.plan.name, it.limit) },
            restore = {
                @Suppress("UNCHECKED_CAST")
                SetupState(it[0] as String, it[1] as Int, it[2] as List<String>, Plan.valueOf(it[3] as String), it[4] as Int)
            },
        )
    }
}
