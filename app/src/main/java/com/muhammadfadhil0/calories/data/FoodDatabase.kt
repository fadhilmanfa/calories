package com.muhammadfadhil0.calories.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.muhammadfadhil0.calories.data.tubuh.WeightDao
import com.muhammadfadhil0.calories.data.tubuh.WeightEntry
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * A saved meal. Room is the cache the UI reads; Supabase `food_entries` is the source of truth (see sync/SyncWorker).
 * [uuid] is the id shared with Supabase; [id] stays local so screens can keep passing a Long around.
 */
@Entity(indices = [Index(value = ["uuid"], unique = true)])
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eatenAt: Long,
    val mealType: String,
    val name: String,
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val photoPath: String,
    // Ingredient breakdown as a JSON array; see toAnalysis().
    @ColumnInfo(defaultValue = "[]") val itemsJson: String = "[]",
    @ColumnInfo(defaultValue = "''") val uuid: String = UUID.randomUUID().toString(),
    // Local edit time; a push only clears pendingSync if the row wasn't edited again meanwhile.
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val pendingSync: Boolean = true,
    // Deleted on this phone but not yet on the server; hidden from every screen.
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    // Object path in the meal-photos bucket, once uploaded.
    val remotePhoto: String? = null
)

/** One request to the AI service, shown in Profile → AI & scan → AI activity log. Never holds the API key. */
@Entity
data class AiLogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val durationMs: Long,
    val feature: String,
    val provider: String,
    val model: String,
    val success: Boolean,
    // Readable summary of what was sent; the photo is stored separately, not as base64.
    val request: String,
    val response: String,
    val error: String?,
    val photoPath: String?
)

// Blocking on purpose: logs are written from a finally block on the IO dispatcher, where suspending may be cancelled.
@Dao
interface AiLogDao {
    @Insert
    fun insert(entry: AiLogEntry): Long

    @Query("SELECT * FROM AiLogEntry ORDER BY startedAt DESC")
    fun all(): Flow<List<AiLogEntry>>

    @Query("SELECT * FROM AiLogEntry ORDER BY startedAt DESC LIMIT -1 OFFSET :keep")
    fun olderThanNewest(keep: Int): List<AiLogEntry>

    @Delete
    fun delete(entries: List<AiLogEntry>)

    @Query("SELECT * FROM AiLogEntry")
    fun allNow(): List<AiLogEntry>

    @Query("DELETE FROM AiLogEntry")
    fun clear()
}

/** Saved AI recommendations for one Analysis period; [dataHash] tells whether the log changed since. */
@Entity
data class AiInsightEntry(
    // "<range>:<period start millis>", e.g. "Week:1796428800000".
    @PrimaryKey val periodKey: String,
    val createdAt: Long,
    val dataHash: String,
    val json: String
)

@Dao
interface AiInsightDao {
    @Query("SELECT * FROM AiInsightEntry WHERE periodKey = :key")
    fun byKey(key: String): Flow<AiInsightEntry?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: AiInsightEntry)

    @Query("DELETE FROM AiInsightEntry")
    suspend fun clearAll()
}

/** Just what the streak needs, so it doesn't load every scan's breakdown. */
data class EatenKcal(val eatenAt: Long, val kcal: Int)

@Dao
interface FoodDao {
    @Insert
    suspend fun insert(entry: FoodEntry)

    @Query("SELECT * FROM FoodEntry WHERE deleted = 0 AND eatenAt >= :start AND eatenAt < :end ORDER BY eatenAt")
    fun forDay(start: Long, end: Long): Flow<List<FoodEntry>>

    @Query("SELECT eatenAt, kcal FROM FoodEntry WHERE deleted = 0 AND eatenAt < :end")
    fun kcalBefore(end: Long): Flow<List<EatenKcal>>

    @Query("SELECT COALESCE(SUM(kcal), 0) FROM FoodEntry WHERE deleted = 0 AND eatenAt >= :start AND eatenAt < :end")
    suspend fun kcalBetween(start: Long, end: Long): Int

    @Query("SELECT COALESCE(SUM(proteinG), 0) FROM FoodEntry WHERE deleted = 0 AND eatenAt >= :start AND eatenAt < :end")
    suspend fun proteinBetween(start: Long, end: Long): Int

    @Query("SELECT * FROM FoodEntry WHERE pendingSync = 1")
    suspend fun pending(): List<FoodEntry>

    @Query("SELECT * FROM FoodEntry WHERE uuid = :uuid")
    suspend fun byUuid(uuid: String): FoodEntry?

    // Matching updatedAt means nobody edited the row while it was being pushed.
    @Query("UPDATE FoodEntry SET pendingSync = 0, remotePhoto = :remotePhoto WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: Long, updatedAt: Long, remotePhoto: String?)

    @Query("UPDATE FoodEntry SET photoPath = :path WHERE id = :id")
    suspend fun setPhotoPath(id: Long, path: String)

    @Query("DELETE FROM FoodEntry WHERE id = :id")
    suspend fun hardDelete(id: Long)

    @Query("DELETE FROM FoodEntry")
    suspend fun clear()

    @Query("SELECT * FROM FoodEntry WHERE id = :id")
    suspend fun byId(id: Long): FoodEntry?

    @Update
    suspend fun update(entry: FoodEntry)
}

// Scans saved before version 2 have no breakdown, so they get an empty list.
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE FoodEntry ADD COLUMN itemsJson TEXT NOT NULL DEFAULT '[]'")
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `AiLogEntry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`startedAt` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `feature` TEXT NOT NULL, " +
                "`provider` TEXT NOT NULL, `model` TEXT NOT NULL, `success` INTEGER NOT NULL, `request` TEXT NOT NULL, " +
                "`response` TEXT NOT NULL, `error` TEXT, `photoPath` TEXT)"
        )
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `AiInsightEntry` (`periodKey` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "`dataHash` TEXT NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`periodKey`))"
        )
    }
}

// Adds the Supabase sync columns. Existing meals get a fresh uuid and stay pending, so they upload on first sign-in.
private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE FoodEntry ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE FoodEntry ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE FoodEntry ADD COLUMN pendingSync INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE FoodEntry ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE FoodEntry ADD COLUMN remotePhoto TEXT")
        // Random v4 UUID in SQL, so every old row gets its own id before the unique index exists.
        db.execSQL(
            "UPDATE FoodEntry SET updatedAt = eatenAt, uuid = lower(hex(randomblob(4))) || '-' || " +
                "lower(hex(randomblob(2))) || '-4' || substr(lower(hex(randomblob(2))), 2) || '-' || " +
                "substr('89ab', abs(random()) % 4 + 1, 1) || substr(lower(hex(randomblob(2))), 2) || '-' || " +
                "lower(hex(randomblob(6)))"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_FoodEntry_uuid` ON `FoodEntry` (`uuid`)")
    }
}

// Weigh-ins (data/tubuh/WeightLog.kt).
private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `WeightEntry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`measuredAt` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `uuid` TEXT NOT NULL DEFAULT '', " +
                "`updatedAt` INTEGER NOT NULL DEFAULT 0, `pendingSync` INTEGER NOT NULL DEFAULT 1, " +
                "`deleted` INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_WeightEntry_uuid` ON `WeightEntry` (`uuid`)")
    }
}

@Database(
    entities = [FoodEntry::class, AiLogEntry::class, AiInsightEntry::class, WeightEntry::class],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun foodDao(): FoodDao
    abstract fun weightDao(): WeightDao
    abstract fun aiLogDao(): AiLogDao
    abstract fun aiInsightDao(): AiInsightDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "calories.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build().also { instance = it }
        }
    }
}
