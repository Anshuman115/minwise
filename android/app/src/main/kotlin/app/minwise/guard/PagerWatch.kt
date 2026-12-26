package app.minwise.guard

/**
 * Tells whether someone who opened one video from a message or a link has swiped on to the next. Scroll events arrive on
 * the main thread and are kept here, because a later content event may replace them in the queue. The screen reader asks
 * from its own thread.
 */
class PagerWatch {
    private var index = -1
    private var settled = false
    private var at = 0L
    private var start = -1
    private var shared = false
    private var done = false
    private var firstPage: Int? = null
    private var page: Int? = null
    private var pageAt = 0L

    /** A vertical move of a pager: the first and last page in view, and which way it went. */
    @Synchronized
    fun onScroll(from: Int, to: Int, deltaY: Int, now: Long) {
        if (deltaY == 0 || from < 0) return
        if (start < 0) {
            start = when {
                from != to -> if (deltaY > 0) from else to
                deltaY > 0 -> maxOf(0, from - 1)
                else -> from
            }
        }
        index = from
        settled = from == to
        at = now
    }

    /**
     * Takes in what is on screen and answers whether the shared video was left for another one. True once per opened
     * player: the next one starts when this one has closed.
     */
    @Synchronized
    fun onScreen(player: Player, now: Long): Boolean {
        if (player.kind == Player.Kind.NONE) {
            forget()
            return false
        }
        // The message bar goes away on later videos, so a player that started as shared stays shared.
        if (player.kind == Player.Kind.SHARED && !shared) {
            shared = true
            // Moves from before this player opened say nothing about it.
            if (now - at > SETTLE_MS * 4) start = -1
        }
        if (player.page != null && player.page != page) {
            page = player.page
            pageAt = now
            if (firstPage == null) firstPage = page
        }
        if (!shared || done || !(scrolledOn(now) || pagedOn(player, now))) return false
        done = true
        return true
    }

    private fun scrolledOn(now: Long) = start >= 0 && settled && index != start && now - at >= SETTLE_MS

    private fun pagedOn(player: Player, now: Long) =
        player.page != null && player.page != firstPage && now - pageAt >= SETTLE_MS

    @Synchronized
    fun forget() {
        index = -1
        start = -1
        settled = false
        shared = false
        done = false
        firstPage = null
        page = null
    }

    companion object {
        const val SETTLE_MS = 120L
    }
}
