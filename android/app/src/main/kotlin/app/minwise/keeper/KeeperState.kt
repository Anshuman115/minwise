package app.minwise.keeper

import app.minwise.data.AiClient
import app.minwise.data.Gatekeeper
import app.minwise.data.Store
import app.minwise.engine.Ask
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Limits
import app.minwise.engine.Turn
import app.minwise.engine.withNote
import java.io.IOException
import java.util.UUID

object KeeperEdits {
    fun change(next: (KeeperConfig) -> KeeperConfig) = Store.update { it.copy(keeper = next(it.keeper)) }

    /** Changes the note at [index], adds one past the end, and removes one that was emptied. */
    fun setNote(index: Int, text: String) {
        val note = text.trim().take(Limits.NOTE_LENGTH)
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

data class Tested(val ok: Boolean, val said: String)

/** One real question to the connected model, so a good result means the Gate will work. */
suspend fun testAi(keeper: KeeperConfig): Tested = try {
    val reply = AiClient.answer(
        keeper, UUID.randomUUID().toString(), listOf(Turn(mine = true, text = Gatekeeper.keeper.test)),
        Ask("Instagram", "this is a test of the connection", 0, "Monday 12:00"),
    )
    Tested(true, "It answered: \"${reply.say}\"")
} catch (e: IOException) {
    Tested(false, AiClient.failure(e))
} catch (e: IllegalArgumentException) {
    Tested(false, AiClient.failure(e))
}
