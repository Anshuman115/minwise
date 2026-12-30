package app.minwise

import android.app.Application
import android.text.format.DateFormat
import app.minwise.data.Gatekeeper
import app.minwise.data.Store
import app.minwise.data.settled
import app.minwise.data.use24Hours
import app.minwise.guard.Sessions
import app.minwise.today.Widgets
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
        Gatekeeper.start(assets)
        use24Hours = { DateFormat.is24HourFormat(this) }
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            launch { Widgets.follow(this@MinwiseApp) }
            Sessions.createChannels(this@MinwiseApp)
            Store.update { it.settled(System.currentTimeMillis()) }
            Store.data.map { it.live.session }.distinctUntilChanged().collect { Sessions.follow(this@MinwiseApp, it) }
        }
    }
}
