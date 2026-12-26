package app.minwise.guard

import app.minwise.data.FeedApp

/**
 * Finds the feed on a screen, or nothing. Pure, so every rule is tested on hand built screens.
 *
 * Ids were read from the live apps in December 2026. Compose test tags show up as raw ids without a package, and hidden
 * copies of other screens stay in the tree, so a node only counts when it is visible and on screen. A screen that no
 * rule knows is left alone.
 */
enum class Do { COVER, BACK }

/** [name] completes the sentence "... is closed." [video] marks a player that keeps playing under a cover. */
data class Surface(val name: String, val box: Box, val action: Do = Do.COVER, val video: Boolean = false)

/** [moved]: the player opened from a message or a link has been swiped to another video. See [PagerWatch]. */
fun surfaceOf(app: FeedApp, root: Snap, screen: Box, moved: Boolean = false): Surface? {
    val view = Screen(root, screen)
    return when (app) {
        FeedApp.REDDIT -> view.reddit()
        FeedApp.X -> view.x()
        FeedApp.INSTAGRAM -> view.instagram(moved)
        FeedApp.YOUTUBE -> view.youtube(moved)
    }?.takeUnless { it.box.isEmpty }
}

/** What kind of video player is on screen, and which page it rests on when that can be told. For [PagerWatch]. */
data class Player(val kind: Kind, val page: Int? = null) {
    enum class Kind { NONE, SHARED, FEED }
}

fun playerOn(app: FeedApp, root: Snap, screen: Box): Player {
    val view = Screen(root, screen)
    return when (app) {
        FeedApp.INSTAGRAM -> when {
            view.shown("${IG}clips_viewer_view_pager") == null -> Player(Player.Kind.NONE)
            view.fromMessage() -> Player(Player.Kind.SHARED)
            else -> Player(Player.Kind.FEED)
        }
        FeedApp.YOUTUBE -> {
            val shorts = view.shown("${YT}reel_recycler") ?: return Player(Player.Kind.NONE)
            // Shorts send no scroll events, but each one has a page view of its own. Between two of them none is full size.
            val page = shorts.find { it.id == "${YT}reel_player_page_container" && it.visible && it.box == shorts.box }
            Player(if (view.fromLink()) Player.Kind.SHARED else Player.Kind.FEED, page?.key)
        }
        FeedApp.REDDIT, FeedApp.X -> Player(Player.Kind.NONE)
    }
}

private val IG = "${FeedApp.INSTAGRAM.id}:id/"
private val YT = "${FeedApp.YOUTUBE.id}:id/"
private val REDDIT = "${FeedApp.REDDIT.id}:id/"

private const val FOR_YOU = "For you"
private const val TRENDING = "Trending"
private val SIDE_FEEDS = setOf("Following", "Favourites", "Favorites")

private val X_LABELS = Labels(descriptions = setOf(FOR_YOU, TRENDING))
private val IG_LABELS = Labels(titleId = "${IG}action_bar_title", titles = SIDE_FEEDS)
private val NO_LABELS = Labels()

fun labelsFor(app: FeedApp): Labels = when (app) {
    FeedApp.X -> X_LABELS
    FeedApp.INSTAGRAM -> IG_LABELS
    FeedApp.REDDIT, FeedApp.YOUTUBE -> NO_LABELS
}

private class Screen(val root: Snap, val screen: Box) {
    fun Snap.onScreen(): Boolean = visible && !box.isEmpty &&
        box.left < screen.right && box.right > screen.left && box.top < screen.bottom && box.bottom > screen.top

    fun Snap.shown(id: String): Snap? = find { it.id == id && it.onScreen() }
    fun shown(id: String): Snap? = root.shown(id)

    private fun Snap.isWide() = box.width > screen.width * 0.7

    private fun cover(
        name: String,
        area: Snap,
        top: Int = area.box.top,
        bottom: Int = area.box.bottom,
        video: Boolean = false,
    ) = Surface(
        name,
        Box(
            maxOf(area.box.left, screen.left), maxOf(top, area.box.top, screen.top),
            minOf(area.box.right, screen.right), minOf(bottom, area.box.bottom, screen.bottom),
        ),
        video = video,
    )

    // Reddit

    fun reddit(): Surface? {
        if (shown("post_detail_scaffold") != null || shown("search_bar_field") != null) return null
        val home = shown("home_screen_surface")
        val sub = home ?: shown("subreddit_screen_surface")
        val surface = sub ?: shown("submitted_posts_screen_surface") ?: return null
        val feed = surface.shown("feed_lazy_column") ?: return null
        val header = shown("top_app_bar") ?: shown("home_revamp_m1_app_bar") ?: shown("${REDDIT}subreddit_toolbar_container")
        val name = if (home != null) "The home feed" else "This feed"
        return cover(name, feed, header?.box?.bottom ?: feed.box.top, shown("bottom_nav")?.box?.top ?: feed.box.bottom)
    }

    // X

    fun x(): Surface? {
        val landing = shown("MainLanding") ?: return null
        if (shown("PostDetail") != null || shown("Search") != null) return null
        val bar = landing.children.lastOrNull()?.takeIf { it.onScreen() && it.box.height < screen.height * 0.15 && it.isWide() }
        val bottom = bar?.box?.top ?: screen.bottom

        landing.shown("ListDetails")?.let { list ->
            val body = list.find { it.scrollable && it.onScreen() && it.isWide() && !it.isRow() } ?: return null
            return cover("This list", body, bottom = bottom)
        }
        landing.shown("SuggestedListsTimeline")?.let { lists ->
            val first = lists.children.firstOrNull { it.onScreen() } ?: return null
            return cover("The list of suggestions", lists, top = first.box.top, bottom = bottom)
        }
        landing.shown("UserProfileScreen")?.let { profile ->
            val tabs = profile.find { row -> row.isRow() && row.children.any { it.isSelectedTab() } } ?: return null
            return cover("This profile's feed", profile, top = tabs.box.bottom, bottom = bottom)
        }
        landing.find { row -> row.isRow() && row.children.any { it.isSelectedTab() && it.says(TRENDING) } }?.let { tabs ->
            return cover("Trending", landing, top = tabs.box.bottom, bottom = bottom)
        }
        if (landing.shown("scaffold_home_tabbed") != null) {
            val tabs = landing.find { row ->
                row.isRow() && row.box.top < screen.top + screen.height / 4 && row.children.any { it.says(FOR_YOU) }
            } ?: return null
            return cover("The home feed", landing, top = tabs.box.bottom, bottom = bottom)
        }
        return null
    }

    private fun Snap.isRow() = scrollable && onScreen() && isWide() && box.height < screen.height / 10
    private fun Snap.isSelectedTab() = selected || children.any { it.selected }
    private fun Snap.says(label: String) = desc == label || children.any { it.desc == label }

    // Instagram

    private fun ig(id: String) = shown(IG + id)

    fun fromMessage() = ig("reply_bar_container_scroll_view") != null || ig("reel_viewer_message_composer") != null

    fun instagram(moved: Boolean): Surface? {
        val bottom = ig("feed_tab")?.box?.top ?: screen.bottom

        ig("clips_viewer_view_pager")?.let { reel ->
            return when {
                moved -> Surface("The next Reel", reel.box, Do.BACK)
                fromMessage() -> null
                isSelected("clips_tab") -> cover("The Reels feed", reel, bottom = bottom, video = true)
                else -> null
            }
        }
        val back = ig("action_bar_button_back")
        val field = ig("action_bar_search_edit_text")
        val results = ig("recycler_view")
        if (back != null && field != null && results != null && ig("search_section_container") != null) {
            return cover("The search feed", results, top = field.box.bottom, bottom = bottom)
        }
        if (isSelected("search_tab") && results != null) {
            val grid = ig("grid_card_layout_container")
            if (grid != null) return cover("Explore", results, top = field?.box?.bottom ?: results.box.top, bottom = bottom)
        }
        val title = ig("action_bar_title")
        if (back != null && title != null && title.text in SIDE_FEEDS && ig("row_feed_profile_header") != null) {
            val top = maxOf(title.box.bottom, ig("action_bar_new_title_container")?.box?.bottom ?: 0)
            return cover("The ${title.text} feed", root, top = top, bottom = bottom)
        }
        ig("swipeable_tab_view_pager")?.let { pager ->
            if (ig("title_logo") != null) {
                val top = ig("action_bar_left_button")?.box?.bottom ?: pager.box.top
                return cover("The home feed", pager, top = top, bottom = bottom)
            }
        }
        ig("profile_viewpager")?.let { return cover("This profile's feed", it, bottom = bottom) }
        return null
    }

    private fun isSelected(tab: String): Boolean {
        val node = ig(tab) ?: return false
        return node.selected || node.find { it.id == "${IG}tab_icon" && it.selected } != null
    }

    // YouTube

    private fun yt(id: String) = shown(YT + id)

    /** A Short opened from a link, a search or a channel has a back button in its toolbar, the Shorts tab has none. */
    fun fromLink() = yt("toolbar")?.children.orEmpty().any { it.className == "android.widget.ImageButton" && it.onScreen() }

    fun youtube(moved: Boolean): Surface? {
        val bar = yt("pivot_bar")
        val bottom = bar?.box?.top ?: screen.bottom

        yt("reel_recycler")?.let { shorts ->
            return when {
                moved -> Surface("The next Short", shorts.box, Do.BACK)
                fromLink() -> null
                // Starts below the toolbar, which keeps the search button in reach.
                else -> cover("The Shorts feed", shorts, top = yt("toolbar")?.box?.bottom ?: shorts.box.top, bottom = bottom, video = true)
            }
        }
        // The logo is only on the bar's own pages, and Home is the first of them. Search and channels show a back button.
        val feed = yt("results") ?: return null
        val home = bar?.find { it.className == "android.widget.Button" }
        if (home?.selected != true || yt("youtube_logo") == null) return null
        // A video playing in the corner was opened on purpose, so it stays in reach.
        val mini = yt("watch_player")?.takeIf { it.box.width < screen.width }
        return cover("The home feed", feed, top = yt("appbar_layout")?.box?.bottom ?: feed.box.top, bottom = minOf(bottom, mini?.box?.top ?: bottom))
    }
}
