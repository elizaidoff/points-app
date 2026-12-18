package com.elizaidoff.kal.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Single-row user profile. */
@Entity
data class Profile(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val photoFile: String? = null,
    val male: Boolean = true,
    val birthYear: Int = 2003,
    val heightCm: Double = 175.0,
    val startWeightKg: Double = 96.0,
    val goalWeightKg: Double = 80.0,
    /** G, B or P */
    val color: String = "W",
    /** color requested in settings; applied when the next week starts */
    val pendingColor: String? = null,
    /** java.time.DayOfWeek value 1=Mon .. 7=Sun */
    val weighDay: Int = 4,
    val weekStartDay: Int = 7,
    val pendingWeekStartDay: Int? = null,
    val appLock: Boolean = false,
    val reminderHour: Int = 21,
    val remindersOn: Boolean = true,
    val onboarded: Boolean = false,
    val createdDay: Long = 0
)

@Entity(indices = [Index("barcode"), Index("name")])
data class Food(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val barcode: String? = null,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val sugar: Double?,
    val fat: Double,
    val satFat: Double?,
    /** letters of colors where this food is ZeroPoint, e.g. "GBP" */
    val zero: String = "",
    /** BASE, LABEL, AI, MANUAL, OFF */
    val source: String = "MANUAL",
    val approx: Boolean = false,
    /** encrypted? no – package photo used for recognition, plain file in app storage */
    val packagePhoto: String? = null,
    val hidden: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** emoji shown when there is no package photo */
    val icon: String = "",
    /** per 100 g; null = not known yet */
    val fiber: Double? = null,
    /** per 100 g; null = not known yet (then all sugar counts as added) */
    val addedSugar: Double? = null,
    /** grams of alcohol per 100 g */
    val alcohol: Double? = null
)

@Entity(indices = [Index("foodId")])
data class Serving(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val foodId: Long,
    val label: String,
    val grams: Double,
    val sort: Int = 0
)

@Entity(indices = [Index("foodId")])
data class OptionGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val foodId: Long,
    val name: String,
    val sort: Int = 0
)

/** Absolute nutrients added to the logged item when this choice is picked. */
@Entity(indices = [Index("groupId")])
data class OptionChoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val label: String,
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val sugar: Double = 0.0,
    val fat: Double = 0.0,
    val satFat: Double = 0.0,
    val sort: Int = 0
)

/** A logged item. Values are a snapshot taken at logging time. */
@Entity(indices = [Index("day")])
data class LogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    /** 0 breakfast, 1 lunch, 2 dinner, 3 snacks */
    val meal: Int,
    val foodId: Long?,
    val name: String,
    val amountLabel: String,
    val grams: Double,
    /** serving id used, -1 for grams */
    val servingId: Long = -1,
    val qty: Double = 1.0,
    /** comma separated choice ids */
    val choiceIds: String = "",
    val choicesLabel: String = "",
    val kcal: Double,
    val protein: Double,
    val sugar: Double,
    val satFat: Double,
    val points: Int,
    val zero: Boolean,
    val approx: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
    val fiber: Double? = null,
    val addedSugar: Double? = null,
    /** exact (unrounded) points of this entry */
    val raw: Double? = null,
    /** carbs (without fiber) and fat of this entry; null = older entry that only kept calories */
    val carbs: Double? = null,
    val fat: Double? = null,
    val alcohol: Double? = null
)

@Entity
data class DayState(
    @PrimaryKey val day: Long,
    val closed: Boolean = false,
    /** LESS, NEAR, MORE */
    val estimate: String? = null,
    val estimatePoints: Int = 0,
    val holiday: Boolean = false,
    val steps: Int = 0,
    /** true = steps typed by hand (sync and the Shabbat median leave them alone) */
    val stepsManual: Boolean? = null
)

@Entity(indices = [Index("day")])
data class Activity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    /** WALK, BRISK, LIGHT, MODERATE, HARD */
    val type: String,
    val minutes: Int,
    val label: String,
    val points: Int,
    val stepsCovered: Int,
    /** 0 light, 1 medium, 2 hard */
    val intensity: Int? = null,
    /** active calories when known (watch) */
    val kcal: Double? = null,
    /** MANUAL, CHAT, GARMIN */
    val source: String? = null,
    /** id of the workout in Health Connect */
    val extId: String? = null
)

@Entity
data class Weight(
    @PrimaryKey val day: Long,
    val kg: Double,
    /** encrypted photo file name, or null */
    val photo: String? = null
)

/** Rules frozen for a week. */
@Entity
data class WeekRule(
    @PrimaryKey val weekStart: Long,
    val dailyPoints: Int,
    val weeklyPoints: Int,
    val color: String,
    val weightUsed: Double
)

@Entity
data class SavedMeal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isShabbat: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(indices = [Index("mealId")])
data class SavedMealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    val foodId: Long?,
    val name: String,
    val amountLabel: String,
    val grams: Double,
    val servingId: Long,
    val qty: Double,
    val choiceIds: String,
    val choicesLabel: String,
    val kcal: Double,
    val protein: Double,
    val sugar: Double,
    val satFat: Double,
    val zero: Boolean,
    val approx: Boolean,
    /** meal slot within a Shabbat template: 0..3 */
    val meal: Int = 2
)

/** Photos waiting for AI analysis (quota/network). */
@Entity
data class PendingPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val file: String,
    /** LABEL or PACKAGE */
    val kind: String,
    val barcode: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
