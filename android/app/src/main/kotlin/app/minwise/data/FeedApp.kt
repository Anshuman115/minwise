package app.minwise.data

/** The apps whose feeds Minwise can close without closing the app. guard/Surfaces.kt finds the feeds in each. */
enum class FeedApp(val id: String) {
    INSTAGRAM("com.instagram.android"),
    YOUTUBE("com.google.android.youtube"),
    REDDIT("com.reddit.frontpage"),
    X("com.twitter.android");

    companion object {
        fun of(id: String): FeedApp? = entries.find { it.id == id }
    }
}
