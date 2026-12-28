package app.minwise.data

import app.minwise.engine.Ask
import app.minwise.engine.Keeper
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Reply
import app.minwise.engine.Turn
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The connection to an AI service that speaks the OpenAI chat format. */
object AiClient {
    private const val TIMEOUT_MS = 20_000

    /** A failure whose message is written for the user. */
    class Refused(message: String) : IOException(message)

    /**
     * One answer from the model. [chat] is a random ID, the same for every message of one conversation. Some services
     * refuse a request without it. Throws [IOException] or [IllegalArgumentException] with a reason.
     */
    suspend fun answer(keeper: KeeperConfig, chat: String, turns: List<Turn>, ask: Ask): Reply {
        val gatekeeper = Gatekeeper.keeper
        gatekeeper.refusal(keeper.ai.url)?.let { throw Refused(it) }
        val body = buildJsonObject {
            put("model", keeper.ai.model.trim())
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", gatekeeper.systemPrompt(keeper, ask))
                }
                turns.forEach {
                    addJsonObject {
                        put("role", if (it.mine) "user" else "assistant")
                        put("content", it.text)
                    }
                }
            }
        }.toString()
        val text = withTimeoutOrNull(TIMEOUT_MS.toLong()) { runInterruptible(Dispatchers.IO) { post(keeper, chat, body) } }
            ?: throw Refused("No answer within ${TIMEOUT_MS / 1000} seconds. Check the address.")
        return gatekeeper.parseReply(contentOf(text))
    }

    /** Why there is no answer, in words for the user. */
    fun failure(e: Exception): String = when (e) {
        is Refused -> e.message.orEmpty()
        is IOException -> "Could not reach the AI service. Check your connection and the address."
        else -> Keeper.UNREADABLE
    }

    private fun post(keeper: KeeperConfig, chat: String, body: String): String {
        val connection = URL("${keeper.ai.url.trim().trimEnd('/')}/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            // A redirect could carry the key to another server.
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("content-type", "application/json")
            connection.setRequestProperty("x-session-id", chat)
            if (keeper.ai.key.isNotBlank()) connection.setRequestProperty("authorization", "Bearer ${keeper.ai.key.trim()}")
            connection.outputStream.use { it.write(body.encodeToByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) throw Refused("The AI service answered $code.")
            return connection.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    private fun contentOf(body: String): String {
        val root = Json.parseToJsonElement(body) as? JsonObject
        val first = (root?.get("choices") as? JsonArray)?.firstOrNull() as? JsonObject
        val content = (first?.get("message") as? JsonObject)?.get("content") as? JsonPrimitive
        return requireNotNull(content?.contentOrNull) { Keeper.UNREADABLE }
    }
}
