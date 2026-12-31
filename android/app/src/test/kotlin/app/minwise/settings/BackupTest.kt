package app.minwise.settings

import app.minwise.data.AppData
import app.minwise.data.Event
import app.minwise.data.EventKind
import app.minwise.data.Preset
import app.minwise.engine.Ai
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Rule
import app.minwise.engine.When
import app.minwise.engine.Window
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val now = 1_798_300_000_000L
    private val rule = Rule("r", "Evenings", targets = listOf("com.reddit.frontpage"), timing = When.DURING, windows = listOf(Window(listOf(1), 60, 120)), limitMin = 20)
    private val full = AppData(
        goalMin = 45, rules = listOf(rule), presets = listOf(Preset("p", "Deep work", 50)),
        keeper = KeeperConfig(
            name = "Ada", level = 4, memory = listOf("night shifts"), aiOn = true, ai = Ai("https://ai.example/v1", "m", "sk-secret"),
            holdFirstSeconds = 20, holdMoreSeconds = 10,
        ),
    )

    @Test
    fun aFileWithoutTheHoldTimesKeepsMine() {
        val text = """{"format":"minwise","version":1,"keeper":{"name":"Bo"}}"""
        val got = Backup.import(text, full).keeper
        assertEquals(20 to 10, got.holdFirstSeconds to got.holdMoreSeconds)
    }

    @Test
    fun aHoldTimeOutOfRangeOrOffTheStepIsRefused() {
        for ((first, more) in listOf(0 to 5, 65 to 5, 12 to 5, 10 to 35, 10 to 7)) {
            val text = Backup.export(full.copy(keeper = full.keeper.copy(holdFirstSeconds = first, holdMoreSeconds = more)), now)
            assertThrows("$first and $more", BadBackup::class.java) { Backup.import(text, full) }
        }
    }

    @Test
    fun aBackupComesBackWholeAndNeverHoldsTheKey() {
        val text = Backup.export(full, now)
        assertFalse(text.contains("sk-secret") || text.contains("\"key\""))
        val mine = AppData(keeper = KeeperConfig(ai = Ai("https://ai.example/v1", "", "my-key")), events = listOf(Event(1, EventKind.PASS)))
        val got = Backup.import(text, mine)
        assertEquals(full.rules to full.presets, got.rules to got.presets)
        assertEquals(full.keeper.copy(ai = full.keeper.ai.copy(key = "my-key")), got.keeper)
        assertEquals(45, got.goalMin)
        assertEquals(mine.events, got.events)
    }

    @Test
    fun hoursWithoutDaysOnlyMatterWhileTheyAreUsed() {
        fun backup(timing: When) = Backup.export(full.copy(rules = listOf(rule.copy(timing = timing, windows = listOf(Window(emptyList(), 60, 120))))), now)
        assertEquals(When.ALWAYS, Backup.import(backup(When.ALWAYS), full).rules.single().timing)
        assertThrows(BadBackup::class.java) { Backup.import(backup(When.DURING), full) }
    }

    @Test
    fun aBackupFromTheExtensionKeepsTheRules() {
        val text = """{"format":"minwise","version":1,"exportedAt":"x","goalMin":60,"keeper":{"name":"Bo","persona":"dry","level":2},"web":{"rules":[{"odd":1}]}}"""
        val got = Backup.import(text, full)
        assertEquals(listOf(60, "Bo", full.rules), listOf(got.goalMin, got.keeper.name, got.rules))
    }

    @Test
    fun aKeyIsNotSentToAnAddressFromAFile() {
        val text = Backup.export(full.copy(keeper = full.keeper.copy(ai = Ai("https://other.example", "m"))), now)
        assertEquals(full.keeper, Backup.import(text, full).keeper)
        val keyOnly = AppData(keeper = KeeperConfig(ai = Ai("", "", "my-key")))
        assertEquals(keyOnly.keeper.ai, Backup.import(text, keyOnly).keeper.ai)
        val fresh = Backup.import(text, AppData()).keeper
        assertEquals("https://other.example" to false, fresh.ai.url to fresh.aiOn)
    }

    @Test
    fun aBadFileIsRefusedWithAReason() {
        val good = Backup.export(full, now)
        val bad = listOf(
            "", "[]", "not json", "{}", good.replace("\"minwise\"", "\"other\""), good.replace("\"version\": 1", "\"version\": 2"),
            good.replace("\"level\": 4", "\"level\": 9"), good.replace("\"start\": 60", "\"start\": 6000"),
            good.replace("\"feeds\"", "\"none\""), good.replace("\"goalMin\": 45", "\"goalMin\": 0"), good.replace("\"focusMin\": 50", "\"focusMin\": -1"),
        )
        for (text in bad) {
            assertTrue(text != good)
            val e = assertThrows(text, BadBackup::class.java) { Backup.import(text, full) }
            assertTrue(!e.message.isNullOrBlank())
        }
    }
}
