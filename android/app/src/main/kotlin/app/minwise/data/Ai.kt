package app.minwise.data

import app.minwise.MinwiseApp
import app.minwise.engine.Ask
import app.minwise.engine.Keeper
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Reply
import app.minwise.engine.Turn
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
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

/** The optional connection to an AI service that speaks the OpenAI chat format. */
object AiClient {
    private const val TIMEOUT_MS = 20_000

    /** A failure whose message is written for the user. */
    class Refused(message: String) : IOException(message)

    /** Asks the connected model, and falls back to the offline Gatekeeper so a check in never gets stuck. */
    suspend fun answer(keeper: KeeperConfig, turns: List<Turn>, ask: Ask): Reply {
        val gatekeeper = MinwiseApp.gatekeeper
        if (!keeper.aiOn || keeper.ai.url.isBlank()) return gatekeeper.answerOffline(keeper, turns, ask)
        return try {
            withTimeoutOrNull(TIMEOUT_MS.toLong()) { answerOnline(gatekeeper, keeper, turns, ask) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: gatekeeper.answerOffline(keeper, turns, ask)
    }

    /** One real check in with the model. Throws [IOException] or [IllegalArgumentException] with a reason. */
    suspend fun answerOnline(gatekeeper: Keeper, keeper: KeeperConfig, turns: List<Turn>, ask: Ask): Reply {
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
        val text = runInterruptible(Dispatchers.IO) { post(keeper, body) }
        return gatekeeper.parseReply(contentOf(text), keeper, ask.passesToday)
    }

    private fun post(keeper: KeeperConfig, body: String): String {
        val url = URL("${keeper.ai.url.trim().trimEnd('/')}/chat/completions")
        // Without https, the key and the conversation can be read on the way.
        if (url.protocol == "http" && !MinwiseApp.gatekeeper.isOwnNetwork(url.host)) {
            throw Refused("Use https:// for this address. http:// is only for a computer on your own network.")
        }
        val connection = url.openConnection() as? HttpURLConnection ?: throw Refused("The address must start with https:// or http://.")
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            // A redirect could carry the key to another server.
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("content-type", "application/json")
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
