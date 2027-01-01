package app.minwise.keeper

import app.minwise.data.AiClient
import app.minwise.data.Gatekeeper
import app.minwise.data.Store
import app.minwise.engine.Ai
import app.minwise.engine.Ask
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Limits
import app.minwise.engine.Turn
import app.minwise.engine.withNote
import app.minwise.kit.UserAction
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

/** The models of a service, asked for with its address and key. */
val getModels = UserAction<Ai, List<String>>("There is no list of models.", AiClient.TIMEOUT_MS, AiClient::failure) { AiClient.models(it) }

/** One real question to the connected model, so a good result means the Gate will work. */
val testAi = UserAction<KeeperConfig, String>("There is no answer.", AiClient.TIMEOUT_MS, AiClient::failure) { keeper ->
    AiClient.answer(
        keeper, UUID.randomUUID().toString(), listOf(Turn(mine = true, text = Gatekeeper.keeper.test)),
        Ask("Instagram", "this is a test of the connection", 0, "Monday 12:00"),
    ).say
}
