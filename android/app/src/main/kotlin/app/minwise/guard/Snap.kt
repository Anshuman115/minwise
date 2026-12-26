package app.minwise.guard

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi

/** A rectangle in screen pixels. Android's Rect is a stub in unit tests. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = width <= 0 || height <= 0
}

/** One node of the screen as it was at one moment. */
class Snap(
    val id: String?,
    val box: Box,
    val visible: Boolean = true,
    val selected: Boolean = false,
    val scrollable: Boolean = false,
    val desc: String? = null,
    val text: String? = null,
    val className: String? = null,
    /** Tells two nodes with the same id apart. */
    val key: Int = 0,
    val children: List<Snap> = emptyList(),
) {
    /** Depth first, this node included. */
    fun find(match: (Snap) -> Boolean): Snap? {
        if (match(this)) return this
        for (child in children) child.find(match)?.let { return it }
        return null
    }
}

/** The only node whose text a rule looks at: Instagram's title above Following and Favourites. */
const val TITLE_ID = "com.instagram.android:id/action_bar_title"

/** The words rules compare with. Any other text or description on screen is dropped the moment it is seen. */
val LABELS = setOf("For you", "Trending", "Following", "Favourites", "Favorites")

/** Reads the tree under a node in one pass, off the main thread. */
class SnapReader {
    private val rect = Rect()
    private var left = 0
    private var wantsDesc = false

    /** Nodes in the last read. */
    val count: Int get() = MAX_NODES - left

    fun read(app: String, root: AccessibilityNodeInfo): Snap {
        left = MAX_NODES
        wantsDesc = app == "com.twitter.android"
        return visit(root)
    }

    private fun visit(node: AccessibilityNodeInfo): Snap {
        left--
        node.getBoundsInScreen(rect)
        val id = node.viewIdResourceName
        val box = Box(rect.left, rect.top, rect.right, rect.bottom)
        val count = node.childCount
        val children = if (count == 0) emptyList() else ArrayList<Snap>(count).also { list ->
            for (i in 0 until count) {
                if (left <= 0) break
                val child = if (Build.VERSION.SDK_INT >= 33) node.getChild(i, PREFETCH) else node.getChild(i)
                if (child != null) list += visit(child)
            }
        }
        return Snap(
            id = id,
            box = box,
            visible = node.isVisibleToUser,
            selected = node.isSelected,
            scrollable = node.isScrollable,
            desc = if (wantsDesc) label(node.contentDescription) else null,
            text = if (id == TITLE_ID) label(node.text) else null,
            className = node.className?.toString(),
            key = node.hashCode(),
            children = children,
        )
    }

    private fun label(text: CharSequence?): String? =
        if (text == null || text.length > MAX_LABEL) null else text.toString().takeIf { it in LABELS }

    private companion object {
        const val MAX_NODES = 2500
        const val MAX_LABEL = 40

        @RequiresApi(33)
        const val PREFETCH = AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_HYBRID
    }
}
