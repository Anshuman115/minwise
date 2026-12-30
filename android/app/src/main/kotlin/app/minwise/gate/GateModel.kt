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
import app.minwise.data.Gatekeeper
import app.minwise.data.Store
import app.minwise.data.aiPassesToday
import app.minwise.data.reason
import app.minwise.data.verdictFor
import app.minwise.data.withPass
import app.minwise.data.withRefusal
import app.minwise.engine.Action
import app.minwise.engine.Ask
import app.minwise.engine.Turn
import app.minwise.engine.withNote
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One conversation at the Gate. Survives a rotation, not a departure. */
class GateModel(private val app: Application) : AndroidViewModel(app) {
    var target by mutableStateOf("")
        private set
    val turns = mutableStateListOf<Turn>()
    var thinking by mutableStateOf(false)
        private set

    /** Why the last message has no answer, or null. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** The longest pass on offer, or null. */
    var offer by mutableStateOf<Int?>(null)
        private set
    var chosen by mutableIntStateOf(1)

    private var asking: Job? = null
    private var chat = ""

    fun open(id: String) {
        if (id == target) return
        target = id
        asking?.cancel()
        chat = UUID.randomUUID().toString()
        turns.clear()
        thinking = false
        offer = null
        problem = null
    }

    fun say(text: String) {
        val said = text.trim()
        if (said.isEmpty() || thinking) return
        turns += Turn(mine = true, text = said)
        problem = null
        ask()
    }

    /** Sends the conversation as it stands. Also tries again after a failure, which stays in view until there is an answer. */
    fun ask() {
        thinking = true
        offer = null
        val now = System.currentTimeMillis()
        val data = Store.now
        val id = target
        val ask = Ask(
            app = Apps.name(app, id),
            because = data.reason(data.verdictFor(id, now)).trimEnd('.'),
            passesToday = data.aiPassesToday(now),
            time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE HH:mm", Locale.UK)),
        )
        asking = viewModelScope.launch {
            val reply = try {
                AiClient.answer(data.keeper, chat, turns.toList(), ask)
            } catch (e: IOException) {
                return@launch fail(e)
            } catch (e: IllegalArgumentException) {
                return@launch fail(e)
            }
            thinking = false
            problem = null
            turns += Turn(mine = false, text = reply.say, action = reply.action, minutes = reply.minutes)
            reply.remember?.let { note -> Store.update { it.copy(keeper = it.keeper.withNote(note)) } }
            when (reply.action) {
                Action.PASS -> {
                    offer = reply.minutes
                    chosen = reply.minutes
                }
                Action.HOLD -> {
                    val pauseMin = Gatekeeper.keeper.level(data.keeper.level).pauseMin
                    Store.update { it.withRefusal(id, pauseMin, why(), System.currentTimeMillis()) }
                }
                Action.ASK -> Unit
            }
        }
    }

    private fun fail(e: Exception) {
        thinking = false
        problem = AiClient.failure(e)
    }

    /** A pass without a reason, after holding the button. */
    fun passFor(minutes: Int) = Store.update { it.withPass(target, minutes, null, System.currentTimeMillis()) }

    fun takePass() {
        val minutes = chosen
        Store.update { it.withPass(target, minutes, why(), System.currentTimeMillis()) }
    }

    private fun why() = turns.filter { it.mine }.joinToString(" / ") { it.text }.take(200)
}
