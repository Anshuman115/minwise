package app.minwise.kit

import app.minwise.engine.Limits
import java.util.concurrent.CountDownLatch
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserActionTest {
    /** Runs everything on the one thread of [runBlocking], as the main thread does in the app. */
    private fun <I, T> CoroutineScope.action(timeoutMs: Long = 1000, work: suspend (I) -> T) =
        UserAction("It was not saved.", timeoutMs, scope = CoroutineScope(SupervisorJob() + coroutineContext[ContinuationInterceptor]!!), work = work)

    @Test
    fun `is pending at once, and a second press does nothing`() = runBlocking {
        var runs = 0
        val go = CompletableDeferred<Unit>()
        val a = action<String, Int> {
            runs++
            go.await()
            it.length
        }
        a.run("four")
        assertEquals(ActionState.Pending(slow = false), a.state)
        a.run("again")
        go.complete(Unit)
        delay(20)
        assertEquals(1, runs)
        assertEquals(ActionState.Success(4), a.state)
    }

    @Test
    fun `shows that it is busy only when it takes a while`() = runBlocking {
        val a = action<Unit, Unit> { delay(Limits.SLOW_MS + 150L) }
        a.run(Unit)
        delay(Limits.SLOW_MS - 80L)
        assertEquals(ActionState.Pending(slow = false), a.state)
        delay(140)
        assertEquals(ActionState.Pending(slow = true), a.state)
        delay(200)
        assertEquals(ActionState.Success(Unit), a.state)
    }

    @Test
    fun `becomes an error when it never ends, keeps its input and can run again`() = runBlocking {
        var hangs = true
        val a = action<String, String>(timeoutMs = 40) { if (hangs) awaitCancellation() else it }
        a.run("my text")
        delay(90)
        assertEquals(ActionState.Failed("It was not saved. It took too long."), a.state)
        assertEquals("my text", a.input)
        hangs = false
        a.run(a.input!!)
        delay(20)
        assertEquals(ActionState.Success("my text"), a.state)
    }

    @Test
    fun `does not wait for work that cannot be cancelled`() = runBlocking {
        val stuck = CountDownLatch(1)
        val a = action<Unit, Unit>(timeoutMs = 40) {
            runInterruptible(Dispatchers.IO) {
                while (stuck.count > 0) try {
                    stuck.await()
                } catch (_: InterruptedException) {
                    // As a file does that is read from a slow cloud drive.
                }
            }
        }
        a.run(Unit)
        delay(120)
        assertTrue("${a.state}", a.state is ActionState.Failed)
        stuck.countDown()
        delay(40)
        assertTrue("a late end changes nothing", a.state is ActionState.Failed)
    }

    @Test
    fun `says the words of an error written for the user, and hides others`() = runBlocking {
        val a = action<Exception, Unit> { throw it }
        a.run(Told("Choose another place."))
        delay(20)
        assertEquals(ActionState.Failed("Choose another place."), a.state)
        a.run(IllegalStateException("ENOSPC"))
        delay(20)
        assertEquals(ActionState.Failed("It was not saved."), a.state)
    }

    @Test
    fun `drops the old run when it is reset`() = runBlocking {
        val a = action<String, String> {
            delay(if (it == "old") 20 else 50)
            it
        }
        a.run("old")
        a.reset()
        assertEquals(ActionState.Idle, a.state)
        a.run("new")
        delay(35)
        assertEquals(ActionState.Pending(slow = false), a.state)
        delay(40)
        assertEquals(ActionState.Success("new"), a.state)
    }
}
