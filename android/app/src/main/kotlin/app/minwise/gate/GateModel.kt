package app.minwise.gate

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.minwise.data.AiClient
import app.minwise.data.Apps
import app.minwise.data.EventKind
import app.minwise.data.Store
import app.minwise.data.clockAt
import app.minwise.data.countToday
import app.minwise.data.reason
import app.minwise.data.verdictFor
import app.minwise.data.withHold
import app.minwise.data.withPass
import app.minwise.engine.Action
import app.minwise.engine.Ask
import app.minwise.engine.Turn
import app.minwise.engine.withNote
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One check in. Survives a rotation, not a departure. */
class GateModel(private val app: Application) : AndroidViewModel(app) {
    var target by mutableStateOf("")
        private set
    val turns = mutableStateListOf<Turn>()
    var thinking by mutableStateOf(false)
        private set

    /** The longest pass on offer, or null. */
    var offer by mutableStateOf<Int?>(null)
        private set
    var chosen by mutableIntStateOf(1)

    private var asking: Job? = null

    fun open(id: String) {
        if (id != target) {
            target = id
            restart()
        }
    }

    fun restart() {
        asking?.cancel()
        turns.clear()
        thinking = false
        offer = null
    }

    fun say(text: String) {
        val said = text.trim()
        if (said.isEmpty() || thinking) return
        turns += Turn(mine = true, text = said)
        thinking = true
        val now = System.currentTimeMillis()
        val data = Store.now
        val id = target
        val ask = Ask(
            app = Apps.name(app, id),
            because = data.reason(data.verdictFor(id, now)).trimEnd('.'),
            passesToday = data.countToday(EventKind.PASS, now),
            minute = clockAt(now).minute,
            time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE HH:mm", Locale.UK)),
        )
        asking = viewModelScope.launch {
            val reply = AiClient.answer(data.keeper, turns.toList(), ask)
            thinking = false
            turns += Turn(mine = false, text = reply.say)
            reply.remember?.let { note -> Store.update { it.copy(keeper = it.keeper.withNote(note)) } }
            when (reply.action) {
                Action.PASS -> {
                    offer = reply.minutes
                    chosen = reply.minutes
                }
                Action.HOLD -> {
                    offer = null
                    Store.update { it.withHold(id, reply.minutes, why(), System.currentTimeMillis()) }
                }
                Action.ASK -> offer = null
            }
        }
    }

    fun takePass() {
        val minutes = chosen
        Store.update { it.withPass(target, minutes, why(), System.currentTimeMillis()) }
    }

    private fun why() = turns.filter { it.mine }.joinToString(" / ") { it.text }.take(200)
}
