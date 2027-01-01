package app.minwise.kit

import app.minwise.engine.Limits
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The clock is virtual, so a slow machine changes nothing. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserActionTest {
    private fun <I, T> TestScope.action(timeoutMs: Long = 1000, work: suspend (I) -> T) =
        UserAction("It was not saved.", timeoutMs, scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)), work = work)

    private fun TestScope.pass(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `is pending at once, and a second press does nothing`() = runTest {
        var runs = 0
        val go = CompletableDeferred<Unit>()
        val a = action<String, Int> {
            runs++
            go.await()
            it.length
        }
        a.run("four")
        assertEquals(ActionState.Pending(slow = false), a.state)
        runCurrent()
        a.run("again")
        go.complete(Unit)
        runCurrent()
        assertEquals(1, runs)
        assertEquals(ActionState.Success(4), a.state)
    }

    @Test
    fun `shows that it is busy only when it takes a while`() = runTest {
        val a = action<Unit, Unit> { delay(Limits.SLOW_MS + 100L) }
        a.run(Unit)
        pass(Limits.SLOW_MS - 1L)
        assertEquals(ActionState.Pending(slow = false), a.state)
        pass(1)
        assertEquals(ActionState.Pending(slow = true), a.state)
        pass(100)
        assertEquals(ActionState.Success(Unit), a.state)
    }

    @Test
    fun `becomes an error when it never ends, keeps its input and can run again`() = runTest {
        var hangs = true
        val a = action<String, String> { if (hangs) awaitCancellation() else it }
        a.run("my text")
        pass(999)
        assertEquals(ActionState.Pending(slow = true), a.state)
        pass(1)
        assertEquals(ActionState.Failed("It was not saved. It took too long."), a.state)
        assertEquals("my text", a.input)
        hangs = false
        a.run(a.input!!)
        runCurrent()
        assertEquals(ActionState.Success("my text"), a.state)
    }

    @Test
    fun `does not wait for work that cannot be cancelled`() = runTest {
        val started = CountDownLatch(1)
        val stuck = CountDownLatch(1)
        val ended = CountDownLatch(1)
        val a = action<Unit, Unit> {
            runInterruptible(Dispatchers.IO) {
                started.countDown()
                while (stuck.count > 0) try {
                    stuck.await()
                } catch (_: InterruptedException) {
                    // As a file does that is read from a slow cloud drive.
                }
                ended.countDown()
            }
        }
        a.run(Unit)
        runCurrent()
        // The thread is real and the clock is not: work cancelled before it starts would never end.
        started.await()
        pass(1000)
        assertTrue("${a.state}", a.state is ActionState.Failed)
        stuck.countDown()
        ended.await()
        runCurrent()
        assertTrue("a late end changes nothing", a.state is ActionState.Failed)
    }

    @Test
    fun `says the words of an error written for the user, and hides others`() = runTest {
        val a = action<Exception, Unit> { throw it }
        a.run(Told("Choose another place."))
        runCurrent()
        assertEquals(ActionState.Failed("Choose another place."), a.state)
        a.run(IllegalStateException("ENOSPC"))
        runCurrent()
        assertEquals(ActionState.Failed("It was not saved."), a.state)
    }

    @Test
    fun `drops the old run when it is reset`() = runTest {
        val a = action<String, String> {
            delay(if (it == "old") 20 else 50)
            it
        }
        a.run("old")
        runCurrent()
        a.reset()
        assertEquals(ActionState.Idle, a.state)
        a.run("new")
        pass(30)
        assertEquals(ActionState.Pending(slow = false), a.state)
        pass(20)
        assertEquals(ActionState.Success("new"), a.state)
    }
}
