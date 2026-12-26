package app.minwise.settings

import app.minwise.data.AppData
import app.minwise.data.Preset
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.KeeperConfig
import app.minwise.engine.LEVELS
import app.minwise.engine.Rule
import app.minwise.engine.When
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The backup file, shared with the Chrome extension. The web part is left alone here. */
@Serializable
private data class BackupFile(
    val format: String,
    val version: Int,
    val exportedAt: String? = null,
    val goalMin: Int? = null,
    val keeper: KeeperConfig? = null,
    val android: AndroidPart? = null,
)

@Serializable
private data class AndroidPart(val rules: List<Rule> = emptyList(), val presets: List<Preset> = emptyList())

class BadBackup(message: String) : Exception(message)

object Backup {
    private const val FORMAT = "minwise"
    private const val VERSION = 1
    private const val MAX_TEXT = 4000

    private val writer = Json {
        prettyPrint = true
        encodeDefaults = true
    }
    private val reader = Json { ignoreUnknownKeys = true }

    fun export(data: AppData, now: Long): String {
        val file = BackupFile(
            FORMAT, VERSION, Instant.ofEpochMilli(now).toString(), data.goalMin,
            data.keeper.copy(ai = data.keeper.ai.copy(key = "")), AndroidPart(data.rules, data.presets),
        )
        // The key is left out altogether, so nobody reading the file wonders whether it belongs there.
        val tree = writer.encodeToJsonElement(BackupFile.serializer(), file).jsonObject
        val keeper = tree.getValue("keeper").jsonObject
        val clean = JsonObject(tree + ("keeper" to JsonObject(keeper + ("ai" to JsonObject(keeper.getValue("ai").jsonObject - "key")))))
        return writer.encodeToString(JsonObject.serializer(), clean)
    }

    /** [data] with the backup applied. Throws [BadBackup] with a reason, and then nothing has changed. */
    fun import(text: String, data: AppData): AppData {
        val file = try {
            reader.decodeFromString<BackupFile>(text)
        } catch (_: IllegalArgumentException) {
            throw BadBackup("This file is not a Minwise backup, or it is damaged.")
        }
        check(file.format == FORMAT) { "This file is not a Minwise backup." }
        check(file.version == VERSION) { "This backup was made by a newer Minwise. Update the app first." }
        file.goalMin?.let { check(it in 1..DAY_MIN) { "The daily goal in this file is out of range." } }
        file.keeper?.let(::checkKeeper)
        file.android?.let { part ->
            check(part.rules.distinctBy { it.id }.size == part.rules.size) { "Two rules in this file share an id." }
            check(part.presets.distinctBy { it.id }.size == part.presets.size) { "Two presets in this file share an id." }
            part.rules.forEach(::checkRule)
            part.presets.forEach(::checkPreset)
        }

        val mine = data.keeper
        return data.copy(
            goalMin = file.goalMin ?: data.goalMin,
            keeper = file.keeper?.let {
                val same = it.ai.url.trim() == mine.ai.url.trim()
                // The key stays on this phone, so a file never replaces the address it goes to.
                // An address that is new here waits until the user turns it on.
                if (!same && (mine.ai.url.isNotBlank() || mine.ai.key.isNotEmpty())) it.copy(ai = mine.ai, aiOn = mine.aiOn)
                else it.copy(ai = it.ai.copy(key = mine.ai.key), aiOn = it.aiOn && same)
            } ?: mine,
            rules = file.android?.rules ?: data.rules,
            presets = file.android?.presets ?: data.presets,
        )
    }

    private inline fun check(ok: Boolean, why: () -> String) {
        if (!ok) throw BadBackup(why())
    }

    private fun checkKeeper(k: KeeperConfig) {
        check(k.level in LEVELS) { "The strictness in this file is out of range." }
        check(k.persona.isNotBlank()) { "The Gatekeeper in this file has no voice." }
        check(k.name.length <= MAX_TEXT && k.goals.length <= MAX_TEXT && k.memory.all { it.length <= MAX_TEXT }) {
            "The Gatekeeper's notes in this file are too long."
        }
    }

    private fun checkRule(r: Rule) {
        val name = r.name.ifBlank { "Untitled" }
        check(r.id.isNotBlank() && r.targets.all { it.isNotBlank() }) { "The rule \"$name\" is not complete." }
        check(r.close != Close.NONE) { "The rule \"$name\" closes nothing." }
        check(r.limitMin == null || r.limitMin in 1..DAY_MIN) { "The daily limit of \"$name\" is out of range." }
        check(r.timing == When.ALWAYS || r.windows.isNotEmpty()) { "The rule \"$name\" has no hours." }
        r.windows.forEach { w ->
            check(w.start in 0 until DAY_MIN && w.end in 0..DAY_MIN && w.days.isNotEmpty() && w.days.all { it in 0..6 }) {
                "The hours of \"$name\" are out of range."
            }
        }
    }

    private fun checkPreset(p: Preset) {
        check(p.id.isNotBlank() && p.focusMin in 1..DAY_MIN && p.breakMin in 0..DAY_MIN && p.rounds in 1..24) {
            "The preset \"${p.name.ifBlank { "Untitled" }}\" is out of range."
        }
    }
}
