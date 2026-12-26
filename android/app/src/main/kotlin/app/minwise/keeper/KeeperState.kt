package app.minwise.keeper

import app.minwise.data.AiClient
import app.minwise.data.Store
import app.minwise.engine.Ask
import app.minwise.engine.KeeperConfig
import app.minwise.engine.NOTE_LENGTH
import app.minwise.engine.Turn
import app.minwise.engine.withNote
import java.io.IOException

object KeeperEdits {
    fun change(next: (KeeperConfig) -> KeeperConfig) = Store.update { it.copy(keeper = next(it.keeper)) }

    /** Changes the note at [index], adds one past the end, and removes one that was emptied. */
    fun setNote(index: Int, text: String) {
        val note = text.trim().take(NOTE_LENGTH)
        change { k ->
            when {
                index !in k.memory.indices -> if (note.isEmpty()) k else k.withNote(note)
                note.isEmpty() -> k.copy(memory = k.memory.filterIndexed { i, _ -> i != index })
                else -> k.copy(memory = k.memory.mapIndexed { i, old -> if (i == index) note else old })
            }
        }
    }

    fun deleteNote(note: String) = change { it.copy(memory = it.memory - note) }
}

fun KeeperConfig.canTest(): Boolean = ai.url.isNotBlank() && ai.model.isNotBlank()

fun KeeperConfig.isUnencrypted(): Boolean = ai.url.trim().startsWith("http://", ignoreCase = true)

/** One real check in with the connected model, so a good result means the Gate will work. Says what came of it. */
suspend fun testAi(keeper: KeeperConfig): String = try {
    val reply = AiClient.answerOnline(
        keeper, listOf(Turn(mine = true, text = "I need to reply to a message, 5 minutes.")),
        Ask("Instagram", "this is a test of the connection", 0, 720, "Monday 12:00"),
    )
    "Connected. It said: \"${reply.say}\""
} catch (e: AiClient.Refused) {
    e.message.orEmpty()
} catch (_: IOException) {
    "Could not reach this address. Check it and your connection."
} catch (_: IllegalArgumentException) {
    "The answer was not in the form Minwise needs. Check the address and the model."
}
