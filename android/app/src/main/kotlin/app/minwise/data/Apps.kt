package app.minwise.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(val id: String, val name: String)

/** Names and icons of installed apps. */
object Apps {
    /** Apps built around a feed, in the order people look for them. */
    private val COMMON = listOf(
        "com.instagram.android", "com.google.android.youtube", "com.reddit.frontpage", "com.twitter.android",
        "com.facebook.katana", "com.zhiliaoapp.musically", "com.instagram.barcelona", "com.snapchat.android",
        "com.linkedin.android", "com.pinterest", "com.tumblr", "xyz.blueskyweb.app", "com.quora.android",
    )

    private val names = ConcurrentHashMap<String, String>()
    private val icons = LruCache<String, ImageBitmap>(80)

    fun name(context: Context, id: String): String = names.getOrPut(id) {
        try {
            val packages = context.packageManager
            packages.getApplicationLabel(packages.getApplicationInfo(id, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            // Removed since the rule was made. The last part of the id is the best name left.
            id.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun cachedIcon(id: String): ImageBitmap? = icons[id]

    suspend fun icon(context: Context, id: String, sizePx: Int): ImageBitmap? = icons[id] ?: withContext(Dispatchers.IO) {
        try {
            context.packageManager.getApplicationIcon(id).toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
                .also { icons.put(id, it) }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Apps with an icon on the home screen: the common feeds first, then the rest by name. */
    suspend fun launchable(context: Context): Pair<List<AppInfo>, List<AppInfo>> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packages = context.packageManager
        val found = packages.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .associateWith { AppInfo(it, name(context, it)) }
        val common = COMMON.mapNotNull(found::get)
        val order = Collator.getInstance()
        common to (found.values - common.toSet()).sortedWith { a, b -> order.compare(a.name, b.name) }
    }
}
