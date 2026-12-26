package app.minwise.state

import app.minwise.MinwiseApp
import app.minwise.data.AiClient
import app.minwise.data.Store
import app.minwise.engine.Ask
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Turn
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** What came of something the user asked for, as a sentence to show. */
data class Outcome(val ok: Boolean, val text: String)

/** Changes to the Gatekeeper. Each one is stored at once. */
object KeeperEdits {
    const val MAX_NOTE = 160

    fun change(next: (KeeperConfig) -> KeeperConfig) = Store.update { it.copy(keeper = next(it.keeper)) }

    /** Changes the note at [index], adds one past the end, and removes one that was emptied. */
    fun setNote(index: Int, text: String) {
        val note = text.trim().take(MAX_NOTE)
        change { k ->
            k.copy(
                memory = when {
                    index !in k.memory.indices -> if (note.isEmpty()) k.memory else k.memory + note
                    note.isEmpty() -> k.memory.filterIndexed { i, _ -> i != index }
                    else -> k.memory.mapIndexed { i, old -> if (i == index) note else old }
                },
            )
        }
    }

    fun deleteNote(note: String) = change { it.copy(memory = it.memory - note) }
}

fun KeeperConfig.canTest(): Boolean = ai.url.isNotBlank() && ai.model.isNotBlank()

/** The key and the conversation would travel in the open. */
fun KeeperConfig.isUnencrypted(): Boolean = ai.url.trim().startsWith("http://", ignoreCase = true)

/** One real check in with the connected model, so a good result means the Gate will work. */
suspend fun testAi(keeper: KeeperConfig): Outcome = try {
    val reply = withTimeoutOrNull(20_000) {
        AiClient.answerOnline(
            MinwiseApp.gatekeeper, keeper, listOf(Turn(mine = true, text = "I need to reply to a message, 5 minutes.")),
            Ask("Instagram", "this is a test of the connection", 0, 720, "Monday 12:00"),
        )
    }
    if (reply == null) Outcome(false, "No answer within 20 seconds. Check the address.")
    else Outcome(true, "Connected. It said: \"${reply.say}\"")
} catch (e: AiClient.Refused) {
    Outcome(false, e.message.orEmpty())
} catch (_: IOException) {
    Outcome(false, "Could not reach this address. Check it and your connection.")
} catch (_: IllegalArgumentException) {
    Outcome(false, "The answer was not in the form Minwise needs. Check the address and the model.")
}
