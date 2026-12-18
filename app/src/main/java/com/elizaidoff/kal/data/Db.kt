package com.elizaidoff.kal.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class FoodUse(val foodId: Long, val cnt: Int)

@Dao
interface KalDao {
    // ---- profile
    @Query("SELECT * FROM Profile WHERE id = 1")
    fun profileFlow(): Flow<Profile?>

    @Query("SELECT * FROM Profile WHERE id = 1")
    suspend fun profile(): Profile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProfile(p: Profile)

    // ---- foods
    @Insert
    suspend fun insertFood(f: Food): Long

    @Update
    suspend fun updateFood(f: Food)

    @Query("SELECT * FROM Food WHERE id = :id")
    suspend fun food(id: Long): Food?

    @Query("SELECT * FROM Food WHERE barcode = :code AND hidden = 0 LIMIT 1")
    suspend fun foodByBarcode(code: String): Food?

    @Query("SELECT * FROM Food WHERE hidden = 0 ORDER BY name")
    fun foodsFlow(): Flow<List<Food>>

    @Query("SELECT * FROM Food WHERE hidden = 0 ORDER BY name")
    suspend fun foods(): List<Food>

    @Query("SELECT * FROM Food WHERE hidden = 0 AND name LIKE '%' || :q || '%' ORDER BY length(name) LIMIT 60")
    suspend fun searchFoods(q: String): List<Food>

    @Query("SELECT COUNT(*) FROM Food")
    suspend fun foodCount(): Int

    @Insert
    suspend fun insertServing(s: Serving): Long

    @Query("DELETE FROM Serving WHERE foodId = :foodId")
    suspend fun deleteServings(foodId: Long)

    @Query("SELECT * FROM Serving WHERE foodId = :foodId ORDER BY sort, id")
    suspend fun servings(foodId: Long): List<Serving>

    @Insert
    suspend fun insertGroup(g: OptionGroup): Long

    @Insert
    suspend fun insertChoice(c: OptionChoice): Long

    @Query("SELECT * FROM OptionGroup WHERE foodId = :foodId ORDER BY sort, id")
    suspend fun groups(foodId: Long): List<OptionGroup>

    @Query("SELECT * FROM OptionChoice WHERE groupId = :groupId ORDER BY sort, id")
    suspend fun choices(groupId: Long): List<OptionChoice>

    // ---- log
    @Insert
    suspend fun insertLog(e: LogEntry): Long

    @Update
    suspend fun updateLog(e: LogEntry)

    @Delete
    suspend fun deleteLog(e: LogEntry)

    @Query("SELECT * FROM LogEntry WHERE day = :day ORDER BY meal, createdAt")
    fun logsFlow(day: Long): Flow<List<LogEntry>>

    @Query("SELECT * FROM LogEntry WHERE day = :day ORDER BY meal, createdAt")
    suspend fun logs(day: Long): List<LogEntry>

    @Query("SELECT * FROM LogEntry WHERE id = :id")
    suspend fun logById(id: Long): LogEntry?

    @Query("SELECT * FROM LogEntry WHERE day BETWEEN :from AND :to ORDER BY day, meal, createdAt")
    suspend fun logsRange(from: Long, to: Long): List<LogEntry>

    @Query("SELECT * FROM LogEntry WHERE day BETWEEN :from AND :to")
    fun logsRangeFlow(from: Long, to: Long): Flow<List<LogEntry>>

    @Query("SELECT * FROM LogEntry WHERE day = :day AND meal = :meal ORDER BY createdAt")
    suspend fun logsMeal(day: Long, meal: Int): List<LogEntry>

    @Query("SELECT foodId, COUNT(*) AS cnt FROM LogEntry WHERE foodId IS NOT NULL AND meal = :meal AND day >= :since GROUP BY foodId ORDER BY cnt DESC LIMIT :limit")
    suspend fun frequentForMeal(meal: Int, since: Long, limit: Int): List<FoodUse>

    @Query("SELECT foodId, COUNT(*) AS cnt FROM LogEntry WHERE foodId IS NOT NULL AND day >= :since GROUP BY foodId ORDER BY cnt DESC LIMIT :limit")
    suspend fun frequent(since: Long, limit: Int): List<FoodUse>

    @Query("SELECT * FROM LogEntry WHERE foodId = :foodId ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastLogOf(foodId: Long): LogEntry?

    @Query("SELECT * FROM LogEntry ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentLogs(limit: Int): List<LogEntry>

    // ---- days
    @Query("SELECT * FROM DayState WHERE day = :day")
    suspend fun dayState(day: Long): DayState?

    @Query("SELECT * FROM DayState WHERE day = :day")
    fun dayStateFlow(day: Long): Flow<DayState?>

    @Query("SELECT * FROM DayState WHERE day BETWEEN :from AND :to")
    suspend fun dayStates(from: Long, to: Long): List<DayState>

    @Query("SELECT * FROM DayState WHERE day BETWEEN :from AND :to")
    fun dayStatesFlow(from: Long, to: Long): Flow<List<DayState>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDay(d: DayState)

    // ---- activity
    @Insert
    suspend fun insertActivity(a: Activity): Long

    @Delete
    suspend fun deleteActivity(a: Activity)

    @Update
    suspend fun updateActivity(a: Activity)

    @Query("SELECT * FROM Activity WHERE day = :day")
    fun activitiesFlow(day: Long): Flow<List<Activity>>

    @Query("SELECT * FROM Activity WHERE day BETWEEN :from AND :to")
    suspend fun activities(from: Long, to: Long): List<Activity>

    @Query("SELECT * FROM Activity WHERE day BETWEEN :from AND :to")
    fun activitiesRangeFlow(from: Long, to: Long): Flow<List<Activity>>

    // ---- weight
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWeight(w: Weight)

    @Delete
    suspend fun deleteWeight(w: Weight)

    @Query("SELECT * FROM Weight ORDER BY day")
    fun weightsFlow(): Flow<List<Weight>>

    @Query("SELECT * FROM Weight ORDER BY day")
    suspend fun weights(): List<Weight>

    // ---- week rules
    @Query("SELECT * FROM WeekRule WHERE weekStart = :ws")
    suspend fun weekRule(ws: Long): WeekRule?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWeekRule(r: WeekRule)

    @Query("SELECT * FROM WeekRule")
    suspend fun weekRules(): List<WeekRule>

    // ---- saved meals
    @Insert
    suspend fun insertMeal(m: SavedMeal): Long

    @Insert
    suspend fun insertMealItem(i: SavedMealItem): Long

    @Query("SELECT * FROM SavedMeal ORDER BY isShabbat DESC, name")
    fun mealsFlow(): Flow<List<SavedMeal>>

    @Query("SELECT * FROM SavedMeal ORDER BY isShabbat DESC, name")
    suspend fun meals(): List<SavedMeal>

    @Query("SELECT * FROM SavedMealItem WHERE mealId = :mealId")
    suspend fun mealItems(mealId: Long): List<SavedMealItem>

    @Query("DELETE FROM SavedMeal WHERE id = :id")
    suspend fun deleteMeal(id: Long)

    @Query("DELETE FROM SavedMealItem WHERE mealId = :id")
    suspend fun deleteMealItems(id: Long)

    // ---- pending photos
    @Insert
    suspend fun insertPending(p: PendingPhoto): Long

    @Delete
    suspend fun deletePending(p: PendingPhoto)

    @Query("SELECT * FROM PendingPhoto ORDER BY createdAt")
    fun pendingFlow(): Flow<List<PendingPhoto>>

    // ---- backup helpers
    @Delete suspend fun deleteFood(f: Food)
    @Insert suspend fun insertFoods(x: List<Food>): List<Long>
    @Insert suspend fun insertServings(x: List<Serving>)
    @Update suspend fun updateServing(x: Serving)

    @Query("SELECT * FROM Serving") suspend fun allServings(): List<Serving>
    @Query("SELECT * FROM OptionGroup") suspend fun allGroups(): List<OptionGroup>
    @Query("SELECT * FROM OptionChoice") suspend fun allChoices(): List<OptionChoice>
    @Query("SELECT * FROM LogEntry") suspend fun allLogs(): List<LogEntry>
    @Query("SELECT * FROM DayState") suspend fun allDays(): List<DayState>
    @Query("SELECT * FROM Activity") suspend fun allActivities(): List<Activity>
    @Query("SELECT * FROM SavedMealItem") suspend fun allMealItems(): List<SavedMealItem>
    @Query("SELECT * FROM Food") suspend fun allFoods(): List<Food>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFoods(x: List<Food>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putServings(x: List<Serving>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGroups(x: List<OptionGroup>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putChoices(x: List<OptionChoice>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putLogs(x: List<LogEntry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDays(x: List<DayState>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putActivities(x: List<Activity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putWeights(x: List<Weight>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRules(x: List<WeekRule>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMeals(x: List<SavedMeal>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMealItems(x: List<SavedMealItem>)

    @Query("DELETE FROM Food") suspend fun clearFoods()
    @Query("DELETE FROM Serving") suspend fun clearServings()
    @Query("DELETE FROM OptionGroup") suspend fun clearGroups()
    @Query("DELETE FROM OptionChoice") suspend fun clearChoices()
    @Query("DELETE FROM LogEntry") suspend fun clearLogs()
    @Query("DELETE FROM DayState") suspend fun clearDays()
    @Query("DELETE FROM Activity") suspend fun clearActivities()
    @Query("DELETE FROM WeekRule") suspend fun clearRules()
    @Query("DELETE FROM SavedMeal") suspend fun clearMeals()
    @Query("DELETE FROM SavedMealItem") suspend fun clearMealItems()

    @Transaction
    suspend fun replaceAll(
        profile: Profile?, foods: List<Food>, servings: List<Serving>, groups: List<OptionGroup>,
        choices: List<OptionChoice>, logs: List<LogEntry>, days: List<DayState>, acts: List<Activity>,
        weights: List<Weight>, rules: List<WeekRule>, meals: List<SavedMeal>, mealItems: List<SavedMealItem>
    ) {
        clearFoods(); clearServings(); clearGroups(); clearChoices(); clearLogs(); clearDays()
        clearActivities(); clearRules(); clearMeals(); clearMealItems()
        if (profile != null) saveProfile(profile)
        putFoods(foods); putServings(servings); putGroups(groups); putChoices(choices); putLogs(logs)
        putDays(days); putActivities(acts); putWeights(weights); putRules(rules); putMeals(meals)
        putMealItems(mealItems)
    }
}

val M1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Food ADD COLUMN fiber REAL")
        db.execSQL("ALTER TABLE Food ADD COLUMN addedSugar REAL")
        db.execSQL("ALTER TABLE LogEntry ADD COLUMN fiber REAL")
        db.execSQL("ALTER TABLE LogEntry ADD COLUMN addedSugar REAL")
        db.execSQL("ALTER TABLE LogEntry ADD COLUMN raw REAL")
    }
}

val M2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Food ADD COLUMN alcohol REAL")
        db.execSQL("ALTER TABLE LogEntry ADD COLUMN carbs REAL")
        db.execSQL("ALTER TABLE LogEntry ADD COLUMN fat REAL")
        db.execSQL("ALTER TABLE LogEntry ADD COLUMN alcohol REAL")
        db.execSQL("ALTER TABLE DayState ADD COLUMN stepsManual INTEGER")
        db.execSQL("ALTER TABLE Activity ADD COLUMN intensity INTEGER")
        db.execSQL("ALTER TABLE Activity ADD COLUMN kcal REAL")
        db.execSQL("ALTER TABLE Activity ADD COLUMN source TEXT")
        db.execSQL("ALTER TABLE Activity ADD COLUMN extId TEXT")
    }
}

@Database(
    entities = [
        Profile::class, Food::class, Serving::class, OptionGroup::class, OptionChoice::class,
        LogEntry::class, DayState::class, Activity::class, Weight::class, WeekRule::class,
        SavedMeal::class, SavedMealItem::class, PendingPhoto::class
    ],
    version = 3,
    exportSchema = true
)
abstract class KalDb : RoomDatabase() {
    abstract fun dao(): KalDao

    companion object {
        @Volatile private var inst: KalDb? = null
        fun get(ctx: Context): KalDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, KalDb::class.java, "kal.db")
                .addMigrations(M1_2, M2_3)
                .build().also { inst = it }
        }
    }
}
