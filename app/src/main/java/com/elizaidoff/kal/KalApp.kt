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
        appScope.launch {
            seedIfEmpty(KalDb.get(this@KalApp).dao())
            com.elizaidoff.kal.data.loadTzameret(this@KalApp, KalDb.get(this@KalApp).dao())
            val up = getSharedPreferences("upgrades", MODE_PRIVATE)
            if (up.getBoolean("recompute_zero", false)) {
                com.elizaidoff.kal.logic.Repo(this@KalApp).recomputeLogs(0)
                up.edit().putBoolean("recompute_zero", false).apply()
            }
            com.elizaidoff.kal.logic.Bus.bump()
            val sp = getSharedPreferences("upgrades", MODE_PRIVATE)
            if (sp.getInt("points", 0) < 2) {
                com.elizaidoff.kal.logic.Repo(this@KalApp).recomputeAllPoints()
                sp.edit().putInt("points", 2).apply()
            }
        }
    }
}
