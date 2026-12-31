package app.minwise.settings

import android.content.ContentResolver
import android.net.Uri
import app.minwise.data.Store
import app.minwise.kit.Told
import app.minwise.kit.UserAction
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

object BackupFiles {
    private const val MAX_BYTES = 2_000_000

    /** One for both, so an import never runs while a file is being written. Its value says what was done. */
    val transfer = UserAction<() -> String, String>("The backup did not finish.") { runInterruptible(Dispatchers.IO, it) }

    fun export(files: ContentResolver, to: Uri) = transfer.run {
        try {
            val out = files.openOutputStream(to, "wt") ?: throw IOException()
            out.use { it.write(Backup.export(Store.now, System.currentTimeMillis()).encodeToByteArray()) }
        } catch (_: IOException) {
            throw Told("The backup could not be saved there. Choose another place.")
        }
        "Backup saved."
    }

    fun import(files: ContentResolver, from: Uri) = transfer.run {
        val text = try {
            val input = files.openInputStream(from) ?: throw IOException()
            input.use { it.readUpTo(MAX_BYTES + 1) }
        } catch (_: IOException) {
            throw Told("This file could not be read. Nothing was changed.")
        }
        if (text.size > MAX_BYTES) throw Told("This file is too large to be a Minwise backup. Nothing was changed.")
        // A file that took too long to read was already reported as failed.
        if (Thread.interrupted()) throw InterruptedException()
        try {
            // Applied to the newest state, so nothing written in between is lost.
            Store.update { Backup.import(text.decodeToString(), it) }
        } catch (e: BadBackup) {
            throw Told("${e.message} Nothing was changed.")
        }
        "Backup applied."
    }

    /** InputStream.readNBytes needs API 33. */
    private fun InputStream.readUpTo(max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
