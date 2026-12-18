package com.elizaidoff.kal

import android.app.Application
import com.elizaidoff.kal.data.KalDb
import com.elizaidoff.kal.data.loadTzameret
import com.elizaidoff.kal.data.seedIfEmpty
import com.elizaidoff.kal.logic.Bus
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.sys.Schedules
import com.elizaidoff.kal.sys.appScope
import kotlinx.coroutines.launch

class KalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Schedules.init(this)
        appScope.launch {
            val dao = KalDb.get(this@KalApp).dao()
            seedIfEmpty(dao)
            loadTzameret(this@KalApp, dao)
            val up = getSharedPreferences("upgrades", MODE_PRIVATE)
            val repo = Repo(this@KalApp)
            // foods saved before fiber / added sugar existed: ask the AI once (retried on later launches if it fails)
            val enriched = try { repo.enrichFoods() } catch (_: Exception) { false }
            if (up.getInt("points", 0) < 5) {
                // v5: "WW today" for the whole history (the old colors stay available in settings)
                repo.switchAllToWw()
            }
            if (enriched || up.getBoolean("recompute_all", false) || up.getInt("points", 0) < 5) {
                repo.recomputeAll()
                up.edit().putBoolean("recompute_all", false).putBoolean("recompute_zero", false).putInt("points", 5).apply()
            }
            Bus.bump()
        }
    }
}
