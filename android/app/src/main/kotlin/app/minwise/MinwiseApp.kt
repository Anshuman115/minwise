package app.minwise

import android.app.Application
import android.text.format.DateFormat
import app.minwise.data.Store
import app.minwise.data.settled
import app.minwise.data.use24Hours
import app.minwise.engine.Keeper
import app.minwise.guard.Sessions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MinwiseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.start(filesDir)
        use24Hours = DateFormat.is24HourFormat(this)
        keeper = lazy { Keeper(assets.open("keeper.json").use { it.readBytes().decodeToString() }) }
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            Sessions.createChannels(this@MinwiseApp)
            Store.update { it.settled(System.currentTimeMillis()) }
            Store.data.map { it.live.session }.distinctUntilChanged().collect { Sessions.follow(this@MinwiseApp, it) }
        }
    }

    companion object {
        private lateinit var keeper: Lazy<Keeper>

        /** The Gatekeeper's voice and rules, read on first use. */
        val gatekeeper: Keeper get() = keeper.value
    }
}
