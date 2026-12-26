package app.minwise.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.minwise.data.Preset
import app.minwise.data.Store
import app.minwise.data.moment
import app.minwise.data.settled
import app.minwise.data.withSession
import app.minwise.data.withoutSession
import app.minwise.engine.MIN
import app.minwise.engine.Phase
import app.minwise.engine.Session
import app.minwise.engine.Stage
import app.minwise.engine.lengthMs
import app.minwise.engine.phaseAt
import java.util.UUID

/** The session being set up on the Focus screen. */
class FocusState(minutes: Int = 25, rounds: Int = 1, rest: Int = 5, apps: List<String>) {
    var minutes by mutableIntStateOf(minutes)
    var rounds by mutableIntStateOf(rounds)
    var rest by mutableIntStateOf(rest)
    var apps by mutableStateOf(apps)

    val canStart: Boolean get() = apps.isNotEmpty()
    val totalMin: Int get() = (session(0).lengthMs / MIN).toInt()

    private fun session(at: Long) = Session(apps, at, minutes, if (rounds > 1) rest else 0, rounds)

    fun start() {
        val now = System.currentTimeMillis()
        val session = session(now)
        Store.update { it.withSession(session, now) }
    }

    fun use(preset: Preset) {
        minutes = preset.focusMin.coerceIn(MINUTES)
        rounds = preset.rounds.coerceIn(ROUNDS)
        rest = preset.breakMin.coerceIn(REST)
        apps = preset.targets
    }

    fun saveAs(name: String) {
        val preset = Preset(UUID.randomUUID().toString(), name.trim(), minutes, rest, rounds, apps)
        Store.update { it.copy(presets = it.presets + preset) }
    }

    companion object {
        val MINUTES = 1..120
        val ROUNDS = 1..8
        val REST = 1..30

        fun deletePreset(id: String) = Store.update { d -> d.copy(presets = d.presets.filter { it.id != id }) }

        val Saver: Saver<FocusState, Any> = listSaver(
            save = { listOf(it.minutes, it.rounds, it.rest, ArrayList(it.apps)) },
            restore = { @Suppress("UNCHECKED_CAST") FocusState(it[0] as Int, it[1] as Int, it[2] as Int, it[3] as List<String>) },
        )
    }
}

/** What a running session says at one moment. */
class SessionView(val session: Session, now: Long) {
    val phase: Phase = session.phaseAt(now)
    val isBreak: Boolean = phase.stage == Stage.BREAK
    val isDone: Boolean = phase.stage == Stage.DONE

    /** Minutes of the focus round or break that is running, which is a full tape. */
    val phaseMin: Int = if (isBreak) session.breakMin else session.focusMin
    val title: String = if (isBreak) "Break" else "Focus"
    val about: String = when {
        isBreak -> "Your apps are open until it ends"
        session.rounds > 1 -> "Round ${phase.round} of ${session.rounds}"
        else -> "Until ${moment(now + phase.leftMs, now)}"
    }

    /** How much of [round] is done, from 0 to 1. */
    fun done(round: Int): Float = when {
        round < phase.round || isBreak && round == phase.round || isDone -> 1f
        round == phase.round -> 1f - phase.leftMs.toFloat() / (session.focusMin * MIN)
        else -> 0f
    }

    companion object {
        /** Records a session that has run out. */
        fun settle() = Store.update { it.settled(System.currentTimeMillis()) }
        fun endEarly() = Store.update { it.withoutSession(System.currentTimeMillis()) }
    }
}
