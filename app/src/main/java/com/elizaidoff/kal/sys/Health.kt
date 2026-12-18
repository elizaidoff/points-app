package com.elizaidoff.kal.sys

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Points
import com.elizaidoff.kal.logic.Repo
import java.time.Instant
import java.time.ZoneId

/**
 * Garmin (or any watch) through Android Health Connect: daily steps and workouts with their active calories.
 * Read only. Every sync re-reads the last days, so data that reached Health Connect late is corrected.
 */
object Health {
    val PERMISSIONS = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(androidx.health.connect.client.records.SleepSessionRecord::class)
    )

    fun available(ctx: Context) = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    fun contract() = PermissionController.createRequestPermissionResultContract()

    suspend fun granted(ctx: Context): Boolean = try {
        available(ctx) && HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions().containsAll(PERMISSIONS)
    } catch (_: Exception) { false }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("health", Context.MODE_PRIVATE)
    fun lastSync(ctx: Context) = sp(ctx).getLong("last", 0L)

    private fun typeOf(t: Int): String = when (t) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "WALK"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "HIKE"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "RUN"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "BIKE"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "SPIN"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "ELLIP"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "SWIM"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "GYM"
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING, ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "STAIRS"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA, ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "YOGA"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "DANCE"
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "SOCCER"
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> "BASKET"
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "TENNIS"
        else -> "OTHER"
    }

    /** Sync steps and workouts of the last [days] days. Returns a short status line. */
    suspend fun sync(ctx: Context, days: Int = 7): String {
        if (!available(ctx)) return "Health Connect לא זמין בטלפון"
        if (!granted(ctx)) return "צריך לאשר גישה ל-Health Connect"
        val hc = HealthConnectClient.getOrCreate(ctx)
        val repo = Repo(ctx)
        val zone = ZoneId.systemDefault()
        val today = Days.today()
        val p = repo.profile()
        val first = maxOf(today - days + 1, p.createdDay.takeIf { it > 0 } ?: (today - days + 1), today - 29)
        var workouts = 0
        for (d in first..today) {
            val date = Days.date(d)
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().let { if (it.isAfter(Instant.now())) Instant.now() else it }
            if (!end.isAfter(start)) continue
            val steps = hc.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(start, end)))[StepsRecord.COUNT_TOTAL] ?: 0L
            repo.syncSteps(d, steps.toInt())
            // sleep: nights that ended on this day
            try {
                val sl = hc.readRecords(ReadRecordsRequest(androidx.health.connect.client.records.SleepSessionRecord::class,
                    TimeRangeFilter.between(start.minusSeconds(12 * 3600), end))).records
                    .filter { !it.endTime.isBefore(start) && it.endTime.isBefore(end) }
                val min = sl.sumOf { java.time.Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()
                if (min > 0) com.elizaidoff.kal.logic.Sleep.sync(ctx, d, min)
            } catch (_: Exception) {}
            val sessions = hc.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(start, end))).records
            for (s in sessions) {
                val range = TimeRangeFilter.between(s.startTime, s.endTime)
                val agg = hc.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, StepsRecord.COUNT_TOTAL), range))
                val kcal = agg[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                val inSteps = (agg[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
                val minutes = java.time.Duration.between(s.startTime, s.endTime).toMinutes().toInt()
                if (minutes <= 0) continue
                val type = typeOf(s.exerciseType)
                val label = (s.title?.takeIf { it.isNotBlank() } ?: Points.activityName(type)) + " · שעון"
                repo.syncWorkout(d, s.metadata.id, type, minutes, kcal, inSteps, label)
                workouts++
            }
        }
        sp(ctx).edit().putLong("last", System.currentTimeMillis()).apply()
        repo.changed()
        return "סונכרן" + if (workouts > 0) " · $workouts אימונים" else ""
    }
}
