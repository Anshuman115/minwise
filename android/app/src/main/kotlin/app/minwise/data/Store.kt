package app.minwise.data

import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.CompletableFuture
import kotlin.concurrent.thread

/** The one source of state: a flow of [AppData] over a single JSON file. */
object Store {
    private const val TAG = "MinwiseStore"
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loaded = CompletableFuture<MutableStateFlow<AppData>>()
    private val state: MutableStateFlow<AppData> by lazy { loaded.join() }

    /** Waits for the first read, which [start] runs beside the rest of the launch. */
    val data: StateFlow<AppData> get() = state
    val now: AppData get() = state.value

    fun start(folder: File) {
        thread(name = "store-load") {
            val file = AtomicFile(File(folder, "minwise.json"))
            val first = load(file)
            loaded.complete(MutableStateFlow(first))
            // A StateFlow only hands over the newest value, so changes made during a write end up in one next write.
            scope.launch {
                var written = first
                state.collect {
                    if (it !== written) {
                        save(file, it)
                        written = it
                    }
                }
            }
        }
    }

    fun update(change: (AppData) -> AppData) = state.update(change)

    private fun load(file: AtomicFile): AppData {
        val text = try {
            file.readFully().decodeToString()
        } catch (_: FileNotFoundException) {
            return AppData()
        } catch (e: IOException) {
            Log.e(TAG, "Could not read the data file", e)
            return AppData()
        }
        return try {
            json.decodeFromString<AppData>(text).trimmed(System.currentTimeMillis())
        } catch (e: IllegalArgumentException) {
            // Not the exception itself: its message quotes the file, which can hold the AI key.
            Log.e(TAG, "The data file is damaged, kept aside as .bad (${e.javaClass.simpleName})")
            file.baseFile.renameTo(File(file.baseFile.path + ".bad"))
            AppData()
        }
    }

    private fun save(file: AtomicFile, value: AppData) {
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.e(TAG, "Could not write the data file", e)
            return
        }
        try {
            out.write(json.encodeToString(AppData.serializer(), value).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            Log.e(TAG, "Could not write the data file", e)
            file.failWrite(out)
        }
    }
}
