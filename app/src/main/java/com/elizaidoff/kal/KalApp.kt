package com.elizaidoff.kal

import android.app.Application
import com.elizaidoff.kal.data.KalDb
import com.elizaidoff.kal.data.seedIfEmpty
import com.elizaidoff.kal.sys.Schedules
import com.elizaidoff.kal.sys.appScope
import kotlinx.coroutines.launch

class KalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Schedules.init(this)
        appScope.launch { seedIfEmpty(KalDb.get(this@KalApp).dao()) }
    }
}
