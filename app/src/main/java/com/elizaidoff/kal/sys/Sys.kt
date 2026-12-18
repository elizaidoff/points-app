package com.elizaidoff.kal.sys

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.elizaidoff.kal.R
import com.elizaidoff.kal.data.Activity
import com.elizaidoff.kal.data.DayState
import com.elizaidoff.kal.data.Food
import com.elizaidoff.kal.data.KalDb
import com.elizaidoff.kal.data.LogEntry
import com.elizaidoff.kal.data.OptionChoice
import com.elizaidoff.kal.data.OptionGroup
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.SavedMeal
import com.elizaidoff.kal.data.SavedMealItem
import com.elizaidoff.kal.data.Serving
import com.elizaidoff.kal.data.WeekRule
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// ===================== encrypted private photos =====================
object Vault {
    private const val ALIAS = "kal_photos_v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun dir(ctx: Context) = File(ctx.filesDir, "vault").apply { mkdirs() }

    /** Encrypts a photo (downscaled) into app-private storage and deletes the source. Returns file name. */
    fun store(ctx: Context, src: File): String {
        val bmp = BitmapFactory.decodeFile(src.absolutePath, BitmapFactory.Options().apply { inSampleSize = 2 })
        val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val enc = c.doFinal(bytes)
        val name = "p_" + System.currentTimeMillis() + ".bin"
        File(dir(ctx), name).outputStream().use { it.write(c.iv); it.write(enc) }
        src.delete()
        return name
    }

    fun load(ctx: Context, name: String): Bitmap? = try {
        val all = File(dir(ctx), name).readBytes()
        val iv = all.copyOfRange(0, 12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        val plain = c.doFinal(all, 12, all.size - 12)
        BitmapFactory.decodeByteArray(plain, 0, plain.size)
    } catch (e: Exception) { null }

    fun delete(ctx: Context, name: String) { File(dir(ctx), name).delete() }
}

/** Plain app-private images (profile photo, package photos for matching). */
object Images {
    fun dir(ctx: Context) = File(ctx.filesDir, "img").apply { mkdirs() }
    fun keep(ctx: Context, src: File, prefix: String): String {
        val bmp = BitmapFactory.decodeFile(src.absolutePath, BitmapFactory.Options().apply { inSampleSize = 4 })
        val name = prefix + System.currentTimeMillis() + ".jpg"
        File(dir(ctx), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return name
    }
    fun file(ctx: Context, name: String) = File(dir(ctx), name)
}

// ===================== backup =====================
object Backup {
    private fun <T> arr(list: List<T>, f: (T) -> JSONObject) = JSONArray().also { a -> list.forEach { a.put(f(it)) } }

    suspend fun toJson(ctx: Context): String {
        val d = KalDb.get(ctx).dao()
        val o = JSONObject()
        o.put("v", 2)
        d.profile()?.let { p ->
            o.put("profile", JSONObject().put("name", p.name).put("male", p.male).put("birthYear", p.birthYear)
                .put("heightCm", p.heightCm).put("startWeightKg", p.startWeightKg).put("goalWeightKg", p.goalWeightKg)
                .put("color", p.color).put("weighDay", p.weighDay).put("weekStartDay", p.weekStartDay)
                .put("appLock", p.appLock).put("reminderHour", p.reminderHour).put("remindersOn", p.remindersOn)
                .put("createdDay", p.createdDay))
        }
        o.put("foods", arr(d.allFoods()) { f -> JSONObject().put("id", f.id).put("name", f.name).put("barcode", f.barcode ?: JSONObject.NULL)
            .put("kcal", f.kcal).put("protein", f.protein).put("carbs", f.carbs).put("sugar", f.sugar ?: JSONObject.NULL)
            .put("fat", f.fat).put("satFat", f.satFat ?: JSONObject.NULL).put("zero", f.zero).put("source", f.source)
            .put("approx", f.approx).put("hidden", f.hidden).put("icon", f.icon)
            .put("fiber", f.fiber ?: JSONObject.NULL).put("addedSugar", f.addedSugar ?: JSONObject.NULL).put("alcohol", f.alcohol ?: JSONObject.NULL) })
        o.put("servings", arr(d.allServings()) { s -> JSONObject().put("id", s.id).put("foodId", s.foodId).put("label", s.label).put("grams", s.grams).put("sort", s.sort) })
        o.put("groups", arr(d.allGroups()) { g -> JSONObject().put("id", g.id).put("foodId", g.foodId).put("name", g.name).put("sort", g.sort) })
        o.put("choices", arr(d.allChoices()) { c -> JSONObject().put("id", c.id).put("groupId", c.groupId).put("label", c.label).put("kcal", c.kcal)
            .put("protein", c.protein).put("carbs", c.carbs).put("sugar", c.sugar).put("fat", c.fat).put("satFat", c.satFat).put("sort", c.sort) })
        o.put("logs", arr(d.allLogs()) { e -> JSONObject().put("id", e.id).put("day", e.day).put("meal", e.meal).put("foodId", e.foodId ?: JSONObject.NULL)
            .put("name", e.name).put("amountLabel", e.amountLabel).put("grams", e.grams).put("servingId", e.servingId).put("qty", e.qty)
            .put("choiceIds", e.choiceIds).put("choicesLabel", e.choicesLabel).put("kcal", e.kcal).put("protein", e.protein)
            .put("sugar", e.sugar).put("satFat", e.satFat).put("points", e.points).put("zero", e.zero).put("approx", e.approx).put("createdAt", e.createdAt)
            .put("fiber", e.fiber ?: JSONObject.NULL).put("addedSugar", e.addedSugar ?: JSONObject.NULL).put("raw", e.raw ?: JSONObject.NULL)
            .put("carbs", e.carbs ?: JSONObject.NULL).put("fat", e.fat ?: JSONObject.NULL).put("alcohol", e.alcohol ?: JSONObject.NULL) })
        o.put("days", arr(d.allDays()) { s -> JSONObject().put("day", s.day).put("closed", s.closed).put("estimate", s.estimate ?: JSONObject.NULL)
            .put("estimatePoints", s.estimatePoints).put("holiday", s.holiday).put("steps", s.steps).put("stepsManual", s.stepsManual == true) })
        o.put("activities", arr(d.allActivities()) { a -> JSONObject().put("id", a.id).put("day", a.day).put("type", a.type).put("minutes", a.minutes)
            .put("label", a.label).put("points", a.points).put("stepsCovered", a.stepsCovered)
            .put("intensity", a.intensity ?: 1).put("kcal", a.kcal ?: JSONObject.NULL).put("source", a.source ?: "MANUAL").put("extId", a.extId ?: JSONObject.NULL) })
        o.put("weights", arr(d.weights()) { w -> JSONObject().put("day", w.day).put("kg", w.kg) })
        o.put("rules", arr(d.weekRules()) { r -> JSONObject().put("weekStart", r.weekStart).put("daily", r.dailyPoints).put("weekly", r.weeklyPoints)
            .put("color", r.color).put("kg", r.weightUsed) })
        o.put("meals", arr(d.meals()) { m -> JSONObject().put("id", m.id).put("name", m.name).put("isShabbat", m.isShabbat) })
        o.put("mealItems", arr(d.allMealItems()) { i -> JSONObject().put("id", i.id).put("mealId", i.mealId).put("foodId", i.foodId ?: JSONObject.NULL)
            .put("name", i.name).put("amountLabel", i.amountLabel).put("grams", i.grams).put("servingId", i.servingId).put("qty", i.qty)
            .put("choiceIds", i.choiceIds).put("choicesLabel", i.choicesLabel).put("kcal", i.kcal).put("protein", i.protein)
            .put("sugar", i.sugar).put("satFat", i.satFat).put("zero", i.zero).put("approx", i.approx).put("meal", i.meal) })
        return o.toString()
    }

    private fun JSONObject.dn(k: String): Double? = if (isNull(k)) null else optDouble(k)
    private fun JSONObject.ln(k: String): Long? = if (isNull(k)) null else optLong(k)
    private fun <T> list(a: JSONArray?, f: (JSONObject) -> T): List<T> = if (a == null) emptyList() else (0 until a.length()).map { f(a.getJSONObject(it)) }

    suspend fun fromJson(ctx: Context, text: String) {
        val o = JSONObject(text)
        val d = KalDb.get(ctx).dao()
        val old = d.profile() ?: Profile()
        val oldPhotos = d.weights().associate { it.day to it.photo }
        val profile = o.optJSONObject("profile")?.let { p ->
            old.copy(name = p.optString("name"), male = p.optBoolean("male", true), birthYear = p.optInt("birthYear", old.birthYear),
                heightCm = p.optDouble("heightCm", old.heightCm), startWeightKg = p.optDouble("startWeightKg", old.startWeightKg),
                goalWeightKg = p.optDouble("goalWeightKg", old.goalWeightKg), color = p.optString("color", "G"),
                weighDay = p.optInt("weighDay", 4), weekStartDay = p.optInt("weekStartDay", 7), appLock = p.optBoolean("appLock"),
                reminderHour = p.optInt("reminderHour", 21), remindersOn = p.optBoolean("remindersOn", true), onboarded = true,
                createdDay = p.optLong("createdDay", Days.today()))
        }
        d.replaceAll(
            profile,
            list(o.optJSONArray("foods")) { Food(it.getLong("id"), it.getString("name"), if (it.isNull("barcode")) null else it.getString("barcode"),
                it.getDouble("kcal"), it.getDouble("protein"), it.getDouble("carbs"), it.dn("sugar"), it.getDouble("fat"), it.dn("satFat"),
                it.optString("zero"), it.optString("source", "MANUAL"), it.optBoolean("approx"), null, it.optBoolean("hidden")).copy(icon = it.optString("icon"), fiber = it.dn("fiber"), addedSugar = it.dn("addedSugar"), alcohol = it.dn("alcohol")) },
            list(o.optJSONArray("servings")) { Serving(it.getLong("id"), it.getLong("foodId"), it.getString("label"), it.getDouble("grams"), it.optInt("sort")) },
            list(o.optJSONArray("groups")) { OptionGroup(it.getLong("id"), it.getLong("foodId"), it.getString("name"), it.optInt("sort")) },
            list(o.optJSONArray("choices")) { OptionChoice(it.getLong("id"), it.getLong("groupId"), it.getString("label"), it.getDouble("kcal"),
                it.getDouble("protein"), it.getDouble("carbs"), it.getDouble("sugar"), it.getDouble("fat"), it.getDouble("satFat"), it.optInt("sort")) },
            list(o.optJSONArray("logs")) { LogEntry(it.getLong("id"), it.getLong("day"), it.getInt("meal"), it.ln("foodId"), it.getString("name"),
                it.getString("amountLabel"), it.getDouble("grams"), it.optLong("servingId", -1), it.optDouble("qty", 1.0), it.optString("choiceIds"),
                it.optString("choicesLabel"), it.getDouble("kcal"), it.getDouble("protein"), it.getDouble("sugar"), it.getDouble("satFat"),
                it.getInt("points"), it.optBoolean("zero"), it.optBoolean("approx"), it.optLong("createdAt"),
                it.dn("fiber"), it.dn("addedSugar"), it.dn("raw"), it.dn("carbs"), it.dn("fat"), it.dn("alcohol")) },
            list(o.optJSONArray("days")) { DayState(it.getLong("day"), it.optBoolean("closed"), if (it.isNull("estimate")) null else it.getString("estimate"),
                it.optInt("estimatePoints"), it.optBoolean("holiday"), it.optInt("steps"), it.optBoolean("stepsManual")) },
            list(o.optJSONArray("activities")) { Activity(it.getLong("id"), it.getLong("day"), it.getString("type"), it.getInt("minutes"),
                it.getString("label"), it.getInt("points"), it.optInt("stepsCovered"), it.optInt("intensity", 1), it.dn("kcal"),
                it.optString("source", "MANUAL"), if (it.isNull("extId") || !it.has("extId")) null else it.getString("extId")) },
            list(o.optJSONArray("weights")) { Weight(it.getLong("day"), it.getDouble("kg"), oldPhotos[it.getLong("day")]) },
            list(o.optJSONArray("rules")) { WeekRule(it.getLong("weekStart"), it.getInt("daily"), it.getInt("weekly"), it.getString("color"), it.getDouble("kg")) },
            list(o.optJSONArray("meals")) { SavedMeal(it.getLong("id"), it.getString("name"), it.optBoolean("isShabbat")) },
            list(o.optJSONArray("mealItems")) { SavedMealItem(it.getLong("id"), it.getLong("mealId"), it.ln("foodId"), it.getString("name"),
                it.getString("amountLabel"), it.getDouble("grams"), it.optLong("servingId", -1), it.optDouble("qty", 1.0), it.optString("choiceIds"),
                it.optString("choicesLabel"), it.getDouble("kcal"), it.getDouble("protein"), it.getDouble("sugar"), it.getDouble("satFat"),
                it.optBoolean("zero"), it.optBoolean("approx"), it.optInt("meal", 2)) }
        )
    }

    fun prefs(ctx: Context) = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)

    /** Writes a dated backup into the folder the user picked (and keeps a copy inside the app). */
    suspend fun auto(ctx: Context): Boolean {
        val json = toJson(ctx)
        File(ctx.filesDir, "backup-latest.json").writeText(json)
        val uri = prefs(ctx).getString("folder", null) ?: return false
        val dir = DocumentFile.fromTreeUri(ctx, Uri.parse(uri)) ?: return false
        val name = "kal-backup-" + java.time.LocalDate.now() + ".json"
        dir.findFile(name)?.delete()
        val f = dir.createFile("application/json", name) ?: return false
        ctx.contentResolver.openOutputStream(f.uri)?.use { it.write(json.toByteArray()) } ?: return false
        // keep the 8 newest
        dir.listFiles().filter { it.name?.startsWith("kal-backup-") == true }.sortedByDescending { it.name }.drop(8).forEach { it.delete() }
        prefs(ctx).edit().putLong("last", System.currentTimeMillis()).apply()
        return true
    }
}

class BackupWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { Backup.auto(applicationContext); return Result.success() }
}

// ===================== reminder =====================
class ReminderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val repo = Repo(ctx)
        val prof = repo.profile()
        if (!prof.remindersOn || !prof.onboarded) return Result.success()
        val now = LocalDateTime.now()
        val today = Days.today()
        val dow = now.dayOfWeek.value
        // no reminders from Friday afternoon until after Shabbat, nor on holidays
        if (dow == 6 || (dow == 5 && now.hour >= 13)) return Result.success()
        if (repo.day(today).holiday) return Result.success()
        if (now.hour < prof.reminderHour) return Result.success()
        if (today in repo.documentedDays()) return Result.success()
        val sp = ctx.getSharedPreferences("rem", Context.MODE_PRIVATE)
        if (sp.getLong("last", -1) == today) return Result.success()
        notify(ctx, "עוד לא תיעדת היום", "טאפ אחד: \"כמו אתמול\", או סגור את היום בהערכה.")
        sp.edit().putLong("last", today).apply()
        return Result.success()
    }

    companion object {
        fun notify(ctx: Context, title: String, text: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(ctx, "rem")
                .setSmallIcon(R.drawable.ic_fg)
                .setContentTitle(title).setContentText(text)
                .setContentIntent(pi).setAutoCancel(true).build()
            NotificationManagerCompat.from(ctx).notify(1, n)
        }
    }
}

object Schedules {
    fun init(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("rem", "תזכורות", NotificationManager.IMPORTANCE_DEFAULT))
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(
            "reminder", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(Duration.ofMinutes(30)).build()
        )
        wm.enqueueUniquePeriodicWork(
            "backup", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupWorker>(Duration.ofDays(1)).build()
        )
    }
}

// ===================== widget =====================
class KalWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        appScope.launch { try { render(ctx.applicationContext) } catch (_: Exception) {} finally { pending.finish() } }
    }

    companion object {
        fun requestUpdate(ctx: Context) {
            val app = ctx.applicationContext
            appScope.launch {
                try { render(app) } catch (_: Exception) {}
            }
        }

        suspend fun render(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, KalWidget::class.java))
            if (ids.isEmpty()) return
            val repo = Repo(ctx)
            val prof = repo.profile()
            if (!prof.onboarded) return
            val today = Days.today()
            val w = repo.week(today)
            val meal = Repo.mealForNow()
            val quick = repo.suggestions(today, meal).take(3)
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            v.setTextViewText(R.id.remaining, w.todayLeft.toString())
            v.setTextViewText(R.id.sub, "נקודות להיום · בבנק " + w.bankLeft)
            val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.root, open)
            val add = PendingIntent.getActivity(
                ctx, 11, Intent(ctx, MainActivity::class.java).putExtra("add_meal", meal),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.add, add)
            val slots = listOf(R.id.q1, R.id.q2, R.id.q3)
            slots.forEachIndexed { i, id ->
                val f = quick.getOrNull(i)
                if (f == null) { v.setTextViewText(id, ""); v.setOnClickPendingIntent(id, open) }
                else {
                    v.setTextViewText(id, f.name)
                    val pi = PendingIntent.getBroadcast(
                        ctx, 100 + i,
                        Intent(ctx, QuickLogReceiver::class.java).putExtra("food", f.id).putExtra("meal", meal),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    v.setOnClickPendingIntent(id, pi)
                }
            }
            mgr.updateAppWidget(ids, v)
        }
    }
}

/** Logs a food from the widget using the way it was last logged. */
class QuickLogReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val foodId = intent.getLongExtra("food", -1)
        val meal = intent.getIntExtra("meal", Repo.mealForNow())
        val pending = goAsync()
        appScope.launch {
            try {
                val repo = Repo(ctx.applicationContext)
                val today = Days.today()
                val last = repo.lastUse(foodId)
                if (last != null) repo.relog(last, today, meal)
                else {
                    val f = repo.dao.food(foodId)
                    if (f != null) {
                        val s = repo.sizes(f).getOrNull(1)
                        repo.logFood(today, meal, f, s, 1.0, s?.grams ?: 100.0, emptyList())
                    }
                }
            } finally { pending.finish() }
        }
    }
}

@Suppress("unused")
private fun unusedTime() = LocalTime.now()
