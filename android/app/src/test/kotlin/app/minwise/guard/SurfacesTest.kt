package app.minwise.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Hand built screens with the ids and shapes read from the live apps in December 2026. */
class SurfacesTest {
    private val screen = Box(0, 0, 1000, 2000)

    private fun node(id: String?, box: Box = screen, vararg children: Snap, build: Snap.() -> Snap = { this }) =
        Snap(id, box, children = children.toList()).build()

    private fun Snap.with(
        visible: Boolean = this.visible, selected: Boolean = this.selected, scrollable: Boolean = this.scrollable,
        desc: String? = this.desc, text: String? = this.text, className: String? = this.className,
    ) = Snap(id, box, visible, selected, scrollable, desc, text, className, children = children)

    private fun find(app: String, root: Snap, moved: Boolean = false) = surfaceOf(app, root, screen, moved)

    // Reddit

    private val reddit = "com.reddit.frontpage"
    private fun redditHome(vararg more: Snap) = node(
        null, screen,
        node("home_screen_surface", screen, node("top_app_bar", Box(0, 100, 1000, 250)), node("feed_lazy_column", Box(0, 100, 1000, 2000))),
        node("bottom_nav", Box(0, 1850, 1000, 2000)), *more,
    )

    @Test
    fun redditHomeIsCoveredBetweenItsBars() =
        assertEquals(Surface("The home feed", Box(0, 250, 1000, 1850)), find(reddit, redditHome()))

    @Test
    fun redditPostsAndSearchStayOpen() {
        assertNull(find(reddit, redditHome(node("post_detail_scaffold"))))
        assertNull(find(reddit, redditHome(node("search_bar_field", Box(0, 100, 1000, 200)))))
    }

    @Test
    fun aHiddenPostBehindTheFeedDoesNotOpenIt() {
        val hidden = node("post_detail_scaffold").with(visible = false)
        val away = node("post_detail_scaffold", Box(1000, 0, 2000, 2000))
        assertEquals("The home feed", find(reddit, redditHome(hidden, away))?.name)
    }

    @Test
    fun aSubredditIsAFeed() {
        val root = node(
            null, screen, node("com.reddit.frontpage:id/subreddit_toolbar_container", Box(0, 50, 1000, 200)),
            node("subreddit_screen_surface", screen, node("feed_lazy_column", Box(0, 0, 1000, 2000))),
        )
        assertEquals(Surface("This feed", Box(0, 200, 1000, 2000)), find(reddit, root))
    }

    // X

    private val x = "com.twitter.android"
    private val xBar = node(null, Box(0, 1850, 1000, 2000))
    private fun tab(label: String, selected: Boolean = false) =
        node(null, Box(0, 200, 300, 300), node(null, Box(10, 210, 290, 290)).with(desc = label)).with(selected = selected)

    private fun tabs(vararg tabs: Snap, top: Int = 200) = node(null, Box(0, top, 1000, top + 100), *tabs).with(scrollable = true)
    private fun landing(vararg children: Snap) = node(null, screen, node("MainLanding", screen, *children, xBar))

    @Test
    fun xHomeIsCoveredBelowItsTabs() {
        val root = landing(node("scaffold_home_tabbed"), tabs(tab("For you", selected = true), tab("Following")))
        assertEquals(Surface("The home feed", Box(0, 300, 1000, 1850)), find(x, root))
    }

    @Test
    fun xPostsAndSearchStayOpen() {
        val home = arrayOf(node("scaffold_home_tabbed"), tabs(tab("For you", selected = true)))
        assertNull(find(x, landing(*home, node("PostDetail"))))
        assertNull(find(x, landing(*home, node("Search"))))
        assertNull(find(x, node(null, screen, *home)))
    }

    @Test
    fun xHomeWithoutItsTabRowIsLeftAlone() {
        assertNull(find(x, landing(node("scaffold_home_tabbed"))))
        assertNull(find(x, landing(node("scaffold_home_tabbed"), tabs(tab("For you"), top = 900))))
    }

    @Test
    fun xExploreIsCoveredOnlyOnTrending() {
        assertEquals(Surface("Trending", Box(0, 300, 1000, 1850)), find(x, landing(tabs(tab("For you"), tab("Trending", selected = true)))))
        assertNull(find(x, landing(tabs(tab("News", selected = true), tab("Trending")))))
    }

    @Test
    fun xListsAndProfilesAreCovered() {
        val body = node(null, Box(0, 400, 1000, 2000)).with(scrollable = true)
        assertEquals(Surface("This list", Box(0, 400, 1000, 1850)), find(x, landing(node("ListDetails", screen, body))))
        val lists = node("SuggestedListsTimeline", Box(0, 100, 1000, 2000), node(null, Box(0, 350, 1000, 600)))
        assertEquals(Surface("The list of suggestions", Box(0, 350, 1000, 1850)), find(x, landing(lists)))
        val profile = node("UserProfileScreen", screen, tabs(tab("Posts", selected = true), top = 900))
        assertEquals(Surface("This profile's feed", Box(0, 1000, 1000, 1850)), find(x, landing(profile)))
    }

    // Instagram

    private val instagram = "com.instagram.android"
    private fun ig(id: String, box: Box = screen, vararg children: Snap) = node("com.instagram.android:id/$id", box, *children)
    private val igBar = ig("feed_tab", Box(0, 1850, 200, 2000))
    private fun reel(vararg more: Snap) = node(null, screen, ig("clips_viewer_view_pager"), igBar, *more)

    @Test
    fun instagramHomeIsCoveredBelowItsHeader() {
        val root = node(
            null, screen, ig("swipeable_tab_view_pager"), ig("title_logo", Box(300, 100, 700, 200)),
            ig("action_bar_left_button", Box(0, 100, 100, 220)), igBar,
        )
        assertEquals(Surface("The home feed", Box(0, 220, 1000, 1850)), find(instagram, root))
        // Messages use the same pager without the logo.
        assertNull(find(instagram, node(null, screen, ig("swipeable_tab_view_pager"), igBar)))
    }

    @Test
    fun theReelsTabIsCovered() {
        val byTab = reel(ig("clips_tab", Box(400, 1850, 600, 2000)).with(selected = true))
        val byIcon = reel(ig("clips_tab", Box(400, 1850, 600, 2000), ig("tab_icon", Box(450, 1900, 550, 1950)).with(selected = true)))
        val cover = Surface("The Reels feed", Box(0, 0, 1000, 1850), video = true)
        assertEquals(cover, find(instagram, byTab))
        assertEquals(cover, find(instagram, byIcon))
    }

    @Test
    fun aReelFromAMessageStaysOpenUntilTheNext() {
        val root = reel(ig("reply_bar_container_scroll_view", Box(0, 1700, 1000, 1850)), ig("clips_tab", Box(400, 1850, 600, 2000)).with(selected = true))
        assertNull(find(instagram, root))
        assertEquals(Do.BACK, find(instagram, root, moved = true)?.action)
        assertEquals(Player(Player.Kind.SHARED), playerOn(instagram, root, screen))
    }

    @Test
    fun aReelOfUnknownOriginIsLeftAlone() = assertNull(find(instagram, reel(ig("clips_tab", Box(400, 1850, 600, 2000)))))

    @Test
    fun instagramExploreAndSearchResultsAreCovered() {
        val field = ig("action_bar_search_edit_text", Box(0, 100, 1000, 240))
        val list = ig("recycler_view", Box(0, 150, 1000, 2000))
        val explore = node(null, screen, field, list, ig("grid_card_layout_container", Box(0, 240, 300, 600)), ig("search_tab", Box(200, 1850, 400, 2000)).with(selected = true), igBar)
        assertEquals(Surface("Explore", Box(0, 240, 1000, 1850)), find(instagram, explore))
        val results = node(null, screen, field, list, ig("action_bar_button_back", Box(0, 100, 100, 200)), ig("search_section_container"), igBar)
        assertEquals("The search feed", find(instagram, results)?.name)
        assertNull(find(instagram, node(null, screen, field, list, igBar)))
    }

    @Test
    fun followingIsCoveredBelowItsTitle() {
        fun titled(text: String?) = node(
            null, screen, ig("action_bar_button_back", Box(0, 100, 100, 200)), ig("action_bar_title", Box(300, 100, 700, 200)).with(text = text),
            ig("action_bar_new_title_container", Box(0, 100, 1000, 230)), ig("row_feed_profile_header", Box(0, 300, 1000, 400)), igBar,
        )
        assertEquals(Surface("The Following feed", Box(0, 230, 1000, 1850)), find(instagram, titled("Following")))
        // A post someone opened has the same parts under another title.
        assertNull(find(instagram, titled(null)))
    }

    // YouTube

    private val youtube = "com.google.android.youtube"
    private fun yt(id: String, box: Box = screen, vararg children: Snap) = node("com.google.android.youtube:id/$id", box, *children)
    private fun ytBar(selected: Int) = yt(
        "pivot_bar", Box(0, 1850, 1000, 2000),
        node(null, Box(0, 1850, 1000, 2000), *Array(4) { i ->
            node(null, Box(i * 250, 1850, i * 250 + 250, 2000)).with(className = "android.widget.Button", selected = i == selected)
        }),
    )
    private val ytTop = yt("appbar_layout", Box(0, 0, 1000, 300), yt("toolbar", Box(0, 160, 1000, 300), yt("youtube_logo", Box(0, 160, 300, 300))))
    private val ytBackTop = yt(
        "appbar_layout", Box(0, 0, 1000, 300),
        yt("toolbar", Box(0, 160, 1000, 300), node(null, Box(0, 160, 160, 300)).with(className = "android.widget.ImageButton")),
    )
    private val results = yt("results", Box(0, 300, 1000, 1850))

    @Test
    fun youtubeHomeIsCovered() =
        assertEquals(Surface("The home feed", Box(0, 300, 1000, 1850)), find(youtube, node(null, screen, ytTop, results, ytBar(0))))

    @Test
    fun youtubeSearchChannelsAndSubscriptionsStayOpen() {
        // Search results and channels keep Home selected in the bar.
        assertNull(find(youtube, node(null, screen, ytBackTop, results, ytBar(0))))
        assertNull(find(youtube, node(null, screen, ytTop, results, ytBar(2))))
    }

    @Test
    fun aVideoInTheCornerStaysInReach() {
        val mini = yt("watch_player", Box(500, 1500, 980, 1800))
        assertEquals(Box(0, 300, 1000, 1500), find(youtube, node(null, screen, ytTop, results, mini, ytBar(0)))?.box)
    }

    @Test
    fun theShortsTabIsCoveredBelowItsSearchButton() {
        val top = yt("appbar_layout", Box(0, 0, 1000, 300), yt("toolbar", Box(0, 160, 1000, 300)))
        val root = node(null, screen, yt("reel_recycler", Box(0, 160, 1000, 1850)), top, ytBar(1))
        assertEquals(Surface("The Shorts feed", Box(0, 300, 1000, 1850), video = true), find(youtube, root))
    }

    @Test
    fun aShortFromALinkStaysOpenUntilTheNext() {
        val root = node(null, screen, yt("reel_recycler", Box(0, 160, 1000, 1850)), ytBackTop, ytBar(1))
        assertNull(find(youtube, root))
        assertEquals(Do.BACK, find(youtube, root, moved = true)?.action)
    }

    @Test
    fun otherAppsAreNeverCovered() = assertNull(find("com.facebook.katana", redditHome()))
}
