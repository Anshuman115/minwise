package app.minwise.kit

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.minwise.engine.Limits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

sealed interface ActionState<out T> {
    data object Idle : ActionState<Nothing>

    /** [slow] once it has taken long enough to show that it is busy. */
    data class Pending(val slow: Boolean) : ActionState<Nothing>
    data class Success<T>(val value: T) : ActionState<T>
    data class Failed(val why: String) : ActionState<Nothing>
}

/** An error whose message is written for the user. */
class Told(message: String) : Exception(message)

/**
 * Everything the user sets off that has to wait goes through this: a request, a file. It is in one of four states and
 * always leaves [ActionState.Pending], so nothing hangs, runs twice or fails unseen. Mirrors extension/src/action.ts.
 *
 * It runs outside the screen. Keep it in an object, not in a composable, and a screen that comes back shows how it went.
 */
class UserAction<I, T>(
    /** What went wrong, in words for the user: "The backup could not be saved." */
    private val failed: String,
    private val timeoutMs: Long = Limits.ACTION_SECONDS * 1000L,
    /** Replaces [failed] where the error itself says more. */
    private val explain: ((Exception) -> String)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val work: suspend (I) -> T,
) {
    var state: ActionState<T> by mutableStateOf(ActionState.Idle)
        private set

    /** What the last run was given. */
    var input: I? = null
        private set
    private var running: Job? = null

    /** Does nothing while the last run is under way. */
    fun run(input: I) {
        if (state is ActionState.Pending) return
        this.input = input
        state = ActionState.Pending(slow = false)
        running = scope.launch {
            val slow = launch {
                delay(Limits.SLOW_MS.toLong())
                state = ActionState.Pending(slow = true)
            }
            // Beside this job, not inside it: a file or a socket can block, and the time limit must not wait for it.
            val working = scope.async { work(input) }
            val end = try {
                ActionState.Success(withTimeout(timeoutMs) { working.await() })
            } catch (e: TimeoutCancellationException) {
                failure(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure(e)
            } finally {
                working.cancel()
                slow.cancel()
            }
            state = end
        }
    }

    /** Back to the start. What is under way is cancelled, and its result no longer counts. */
    fun reset() {
        running?.cancel()
        state = ActionState.Idle
    }

    /** For the screen that shows how it went: once the user leaves it, they have seen that. What is under way goes on. */
    @Composable
    fun EndsWithScreen() = DisposableEffect(this) {
        onDispose { if (state !is ActionState.Pending) state = ActionState.Idle }
    }

    private fun failure(e: Exception): ActionState.Failed {
        if (e !is Told) Log.e("Minwise", failed, e)
        return ActionState.Failed(
            when {
                explain != null -> explain(e)
                e is Told -> e.message.orEmpty()
                e is TimeoutCancellationException -> "$failed It took too long."
                else -> failed
            },
        )
    }
}
