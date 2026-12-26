package app.minwise.data

import android.content.res.AssetManager
import app.minwise.engine.Keeper

/** The Gatekeeper's voice and rules, from shared/keeper.json. */
object Gatekeeper {
    private lateinit var assets: AssetManager
    val keeper: Keeper by lazy { Keeper(assets.open("keeper.json").use { it.readBytes().decodeToString() }) }

    fun start(assets: AssetManager) {
        this.assets = assets
    }
}
