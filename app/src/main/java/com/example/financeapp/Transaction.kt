package com.example.financeapp

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * `seq` distinguishes genuinely identical rows inside one statement (two ₹50 chai payments on the
 * same day) while still letting a re-import of the same file be recognised as duplicates.
 */
@Entity(
    tableName = "transactions",
    indices = [Index(value = ["date", "description", "amount", "seq"], unique = true)]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val description: String,
    val amount: Double,
    val type: TransactionType,
    val category: String,
    val isInvestment: Boolean = false,
    val seq: Int = 0,
    @ColumnInfo(defaultValue = "''") val note: String = ""
)

/** "All payments to <key> go to <category>", learned when the user recategorises a payment. */
@Entity(tableName = "merchant_rules")
data class MerchantRule(
    @PrimaryKey val key: String,
    val category: String
)

/** Monthly spending limit for one category. */
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val category: String,
    val monthlyLimit: Double
)

/** A category the user added, with optional comma separated keywords for automatic sorting. */
@Entity(tableName = "custom_categories")
data class CustomCategory(
    @PrimaryKey val name: String,
    val keywords: String
)

/** A built-in category the user removed. */
@Entity(tableName = "hidden_categories")
data class HiddenCategory(
    @PrimaryKey val name: String
)

/** A savings goal. Progress is entered by hand, so it works without any bank connection. */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Double,
    val saved: Double,
    val deadline: Long?
)

enum class CaptureStatus { PENDING, ADDED, DISMISSED }

/**
 * A payment read from a notification. Only the parsed details are kept, never the original text.
 * PENDING ones wait in Review, ADDED ones became a transaction, DISMISSED ones were ignored.
 */
@Entity(tableName = "captured", indices = [Index(value = ["timeMillis"])])
data class Captured(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMillis: Long,
    val amount: Double,
    val type: TransactionType,
    val description: String,
    val source: String,
    val sourceId: String,
    val reference: String,
    val confidence: Int,
    val status: CaptureStatus,
    val transactionId: Long?
)

@Dao
interface TransactionDao {
    /** Returns the new row ids; -1 marks a row ignored as a duplicate. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(transactions: List<Transaction>): List<Long>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    @Query("UPDATE transactions SET category = :category, isInvestment = :isInvestment WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String, isInvestment: Boolean)

    @Query("SELECT * FROM transactions")
    suspend fun getAllOnce(): List<Transaction>

    @Query("UPDATE transactions SET category = :category, isInvestment = :isInvestment WHERE id IN (:ids)")
    suspend fun updateCategoryForIds(ids: List<Long>, category: String, isInvestment: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: MerchantRule)

    @Query("SELECT * FROM merchant_rules")
    suspend fun getRules(): List<MerchantRule>

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAllRules()

    @Query("SELECT * FROM merchant_rules ORDER BY `key`")
    fun getRulesFlow(): Flow<List<MerchantRule>>

    @Query("DELETE FROM merchant_rules WHERE `key` = :key")
    suspend fun deleteRule(key: String)

    @Query("SELECT * FROM budgets")
    fun getBudgetsFlow(): Flow<List<Budget>>

    @Query("SELECT * FROM budgets")
    suspend fun getBudgetsOnce(): List<Budget>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: Budget)

    @Query("DELETE FROM budgets WHERE category = :category")
    suspend fun deleteBudget(category: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAllBudgets()

    @Query("SELECT * FROM custom_categories ORDER BY name")
    fun getCustomFlow(): Flow<List<CustomCategory>>

    @Query("SELECT * FROM custom_categories")
    suspend fun getCustomOnce(): List<CustomCategory>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustom(category: CustomCategory)

    @Query("DELETE FROM custom_categories WHERE name = :name")
    suspend fun deleteCustom(name: String)

    @Query("DELETE FROM custom_categories")
    suspend fun deleteAllCustom()

    @Query("SELECT * FROM hidden_categories")
    fun getHiddenFlow(): Flow<List<HiddenCategory>>

    @Query("SELECT * FROM hidden_categories")
    suspend fun getHiddenOnce(): List<HiddenCategory>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hide(category: HiddenCategory)

    @Query("DELETE FROM hidden_categories WHERE name = :name")
    suspend fun unhide(name: String)

    @Query("DELETE FROM hidden_categories")
    suspend fun deleteAllHidden()

    /** Moves payments of one type out of a category that is being removed. */
    @Query("UPDATE transactions SET category = :to, isInvestment = 0 WHERE category = :from AND type = :type")
    suspend fun moveCategory(from: String, to: String, type: TransactionType): Int

    @Query("DELETE FROM merchant_rules WHERE category = :category")
    suspend fun deleteRulesForCategory(category: String)

    /** Next free `seq` for a row identical to an existing one (used by "add anyway" and manual entries). */
    @Query("SELECT COALESCE(MAX(seq), -1) + 1 FROM transactions WHERE date = :date AND description = :description AND amount = :amount")
    suspend fun nextSeq(date: Long, description: String, amount: Double): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOne(transaction: Transaction): Long

    @Query("UPDATE transactions SET date = :date, description = :description, amount = :amount, type = :type, seq = :seq, note = :note WHERE id = :id")
    suspend fun updateDetails(id: Long, date: Long, description: String, amount: Double, type: TransactionType, seq: Int, note: String)

    @Insert
    suspend fun insertCaptured(captured: Captured): Long

    @Query("SELECT * FROM captured WHERE timeMillis >= :since")
    suspend fun capturedSince(since: Long): List<Captured>

    @Query("SELECT * FROM captured WHERE status = 'PENDING' ORDER BY timeMillis DESC")
    fun getPendingFlow(): Flow<List<Captured>>

    @Query("UPDATE captured SET status = :status, transactionId = :transactionId WHERE id = :id")
    suspend fun updateCaptured(id: Long, status: CaptureStatus, transactionId: Long?)

    @Query("SELECT t.* FROM transactions t INNER JOIN captured c ON c.transactionId = t.id WHERE c.status = 'ADDED'")
    suspend fun autoTransactions(): List<Transaction>

    @Query("DELETE FROM captured")
    suspend fun deleteAllCaptured()

    @Query("DELETE FROM captured WHERE status != 'PENDING' AND timeMillis < :before")
    suspend fun pruneCaptured(before: Long)

    @Query("SELECT * FROM goals ORDER BY id")
    fun getGoalsFlow(): Flow<List<Goal>>

    @Query("SELECT * FROM goals")
    suspend fun getGoalsOnce(): List<Goal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: Goal): Long

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("DELETE FROM goals")
    suspend fun deleteAllGoals()

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Database(entities = [Transaction::class, MerchantRule::class, Budget::class, CustomCategory::class, HiddenCategory::class, Goal::class, Captured::class], version = 7, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** Keeps imported transactions; adds the table for payments read from notifications. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `captured` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timeMillis` INTEGER NOT NULL, `amount` REAL NOT NULL, `type` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, `source` TEXT NOT NULL, `sourceId` TEXT NOT NULL, " +
                        "`reference` TEXT NOT NULL, `confidence` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                        "`transactionId` INTEGER)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_timeMillis` ON `captured` (`timeMillis`)")
            }
        }

        /** Keeps imported transactions; adds the note column and the goals table. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `note` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `target` REAL NOT NULL, `saved` REAL NOT NULL, `deadline` INTEGER)"
                )
            }
        }

        /** Keeps imported transactions; only adds the category tables. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_categories` " +
                        "(`name` TEXT NOT NULL, `keywords` TEXT NOT NULL, PRIMARY KEY(`name`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hidden_categories` " +
                        "(`name` TEXT NOT NULL, PRIMARY KEY(`name`))"
                )
            }
        }

        /** Keeps imported transactions; only adds the budgets table. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budgets` " +
                        "(`category` TEXT NOT NULL, `monthlyLimit` REAL NOT NULL, PRIMARY KEY(`category`))"
                )
            }
        }

        /** Keeps imported transactions; only adds the learned-rules table. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `merchant_rules` " +
                        "(`key` TEXT NOT NULL, `category` TEXT NOT NULL, PRIMARY KEY(`key`))"
                )
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "finance.db"
            )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                // v1 never held real data, so resetting from v1 is fine.
                .fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
        }
    }
}
