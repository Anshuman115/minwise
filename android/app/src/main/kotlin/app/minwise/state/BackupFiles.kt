package app.minwise.state

import android.content.Context
import android.net.Uri
import app.minwise.data.Backup
import app.minwise.data.BadBackup
import app.minwise.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Reads and writes backups at the places the system file picker hands out. */
object BackupFiles {
    private const val MAX_BYTES = 2_000_000

    suspend fun export(context: Context, to: Uri): Outcome = withContext(Dispatchers.IO) {
        try {
            val out = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException()
            out.use { it.write(Backup.export(Store.now, System.currentTimeMillis()).encodeToByteArray()) }
            Outcome(true, "Backup saved.")
        } catch (_: IOException) {
            Outcome(false, "The backup could not be saved there. Choose another place.")
        }
    }

    suspend fun import(context: Context, from: Uri): Outcome = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(from) ?: throw IOException()
            val bytes = input.use { it.readUpTo(MAX_BYTES + 1) }
            if (bytes.size > MAX_BYTES) throw BadBackup("This file is too large to be a Minwise backup.")
            val text = bytes.decodeToString()
            // Applied to the newest state, so nothing written in between is lost.
            Store.update { Backup.import(text, it) }
            Outcome(true, "Backup applied.")
        } catch (e: BadBackup) {
            Outcome(false, "${e.message} Nothing was changed.")
        } catch (_: IOException) {
            Outcome(false, "This file could not be read. Nothing was changed.")
        }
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
