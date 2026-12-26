package app.minwise.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagerWatchTest {
    private val watch = PagerWatch()
    private val shared = Player(Player.Kind.SHARED)
    private val feed = Player(Player.Kind.FEED)
    private val none = Player(Player.Kind.NONE)

    @Test
    fun swipingToTheNextVideoCountsOnceItHasSettled() {
        assertFalse(watch.onScreen(shared, 1000))
        watch.onScroll(0, 1, 300, 1100)
        assertFalse(watch.onScreen(shared, 1400))
        watch.onScroll(1, 1, 900, 1500)
        assertFalse(watch.onScreen(shared, 1550))
        assertTrue(watch.onScreen(shared, 1620))
        // Back is pressed once, not again while the player closes.
        assertFalse(watch.onScreen(shared, 1700))
    }

    @Test
    fun letGoHalfwayStaysOnTheSameVideo() {
        watch.onScreen(shared, 1000)
        watch.onScroll(0, 1, 300, 1100)
        watch.onScroll(0, 0, -300, 1300)
        assertFalse(watch.onScreen(shared, 2000))
    }

    @Test
    fun aFastSwipeWithOneEventIsSeen() {
        watch.onScreen(shared, 1000)
        watch.onScroll(1, 1, 1200, 1100)
        assertTrue(watch.onScreen(shared, 1300))
    }

    @Test
    fun theMessageBarMayGoAwayOnTheNextVideo() {
        watch.onScreen(shared, 1000)
        watch.onScroll(0, 1, 300, 1100)
        watch.onScroll(1, 1, 900, 1300)
        assertTrue(watch.onScreen(feed, 1500))
    }

    @Test
    fun theFeedItselfIsNotAShared() {
        watch.onScreen(feed, 1000)
        watch.onScroll(1, 1, 900, 1100)
        assertFalse(watch.onScreen(feed, 1500))
    }

    @Test
    fun theNextSharedVideoStartsFresh() {
        swipingToTheNextVideoCountsOnceItHasSettled()
        assertFalse(watch.onScreen(none, 2000))
        assertFalse(watch.onScreen(shared, 5000))
        watch.onScroll(1, 1, 900, 5100)
        assertTrue(watch.onScreen(shared, 5300))
    }

    @Test
    fun oldMovesOfAnotherListDoNotCount() {
        watch.onScroll(4, 9, 500, 1000)
        watch.onScroll(7, 7, 500, 1100)
        assertFalse(watch.onScreen(shared, 9000))
    }

    @Test
    fun anotherPageCountsWhenThePlayerSendsNoScrollEvents() {
        assertFalse(watch.onScreen(shared.copy(page = 7), 1000))
        assertFalse(watch.onScreen(shared, 1300))
        assertFalse(watch.onScreen(shared.copy(page = 7), 1600))
        assertFalse(watch.onScreen(shared.copy(page = 8), 2000))
        assertTrue(watch.onScreen(shared.copy(page = 8), 2300))
    }
}
