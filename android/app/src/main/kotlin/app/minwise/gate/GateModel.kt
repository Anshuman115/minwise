package app.minwise.gate

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import app.minwise.data.AiClient
import app.minwise.data.Gatekeeper
import app.minwise.data.Store
import app.minwise.data.aiPassesToday
import app.minwise.data.reason
import app.minwise.data.verdictFor
import app.minwise.data.withPass
import app.minwise.data.withRefusal
import app.minwise.engine.Action
import app.minwise.engine.Ask
import app.minwise.engine.Limits
import app.minwise.engine.MIN
import app.minwise.engine.Reply
import app.minwise.engine.Turn
import app.minwise.engine.withNote
import app.minwise.kit.ActionState
import app.minwise.kit.UserAction
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * One conversation at the Gate. It outlives the card: when the user goes elsewhere while the AI answers, the answer is
 * there when they come back. It ends with a pass or a "Not now", or once its noes no longer count.
 */
class GateModel private constructor(val target: String, private val name: String) {
    val turns = mutableStateListOf<Turn>()
    var chosen by mutableIntStateOf(1)

    private val chat = UUID.randomUUID().toString()
    private var leftAt: Long? = null
    private var passed = false

    private val asking = UserAction<List<Turn>, Reply>("There is no answer.", AiClient.TIMEOUT_MS, AiClient::failure) { said ->
        val now = System.currentTimeMillis()
        val data = Store.now
        val ask = Ask(
            app = name,
            because = data.reason(data.verdictFor(target, now)).trimEnd('.'),
            passesToday = data.aiPassesToday(now),
            time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE HH:mm", Locale.UK)),
        )
        val reply = AiClient.answer(data.keeper, chat, said, ask)
        turns += Turn(mine = false, text = reply.say, action = reply.action, minutes = reply.minutes)
        reply.remember?.let { note -> Store.update { it.copy(keeper = it.keeper.withNote(note)) } }
        when (reply.action) {
            Action.PASS -> chosen = reply.minutes
            Action.HOLD -> {
                val pauseMin = Gatekeeper.keeper.level(data.keeper.level).pauseMin
                Store.update { it.withRefusal(target, pauseMin, System.currentTimeMillis()) }
            }
            Action.ASK -> Unit
        }
        reply
    }

    val thinking: Boolean get() = asking.state is ActionState.Pending

    /** Why the last message has no answer, or null. */
    val problem: String? get() = (asking.state as? ActionState.Failed)?.why

    /** The longest pass on offer, or null. */
    val offer: Int? get() = (asking.state as? ActionState.Success)?.value?.takeIf { it.action == Action.PASS }?.minutes

    /** False when nothing was sent, so the field keeps its text. */
    fun say(text: String): Boolean {
        val said = text.trim()
        if (said.isEmpty() || thinking) return false
        turns += Turn(mine = true, text = said)
        ask()
        return true
    }

    /** Sends the conversation as it stands. Also tries again after a failure. */
    fun ask() = asking.run(turns.toList())

    /** Gives one pass, however often the button is pressed on the way out. */
    fun pass(minutes: Int, byAi: Boolean) {
        if (passed) return
        passed = true
        Store.update { it.withPass(target, minutes, byAi, System.currentTimeMillis()) }
    }

    fun leave() {
        leftAt = SystemClock.elapsedRealtime()
    }

    private fun isOver(): Boolean = leftAt?.let { SystemClock.elapsedRealtime() - it > Limits.NOES_WITHIN_MIN * MIN } ?: false

    companion object {
        private var last: GateModel? = null

        /** The conversation about [target] that is still going on, or a new one. */
        fun of(target: String, name: String): GateModel {
            last?.takeIf { it.target == target && !it.isOver() }?.let {
                it.leftAt = null
                return it
            }
            end()
            return GateModel(target, name).also { last = it }
        }

        fun end() {
            last?.asking?.reset()
            last = null
        }
    }
}
