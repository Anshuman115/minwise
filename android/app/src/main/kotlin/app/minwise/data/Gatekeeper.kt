package app.minwise.data

import android.content.res.AssetManager
import app.minwise.engine.Keeper
import kotlinx.serialization.json.Json

/** The Gatekeeper's levels and words, from shared/keeper.json, and the lines shown on a closed feed. */
object Gatekeeper {
    private lateinit var assets: AssetManager
    val keeper: Keeper by lazy { Keeper(read("keeper.json")) }
    val lines: List<String> by lazy { Json.decodeFromString(read("lines.json")) }

    private fun read(name: String) = assets.open(name).use { it.readBytes().decodeToString() }

    fun start(assets: AssetManager) {
        this.assets = assets
    }
}
