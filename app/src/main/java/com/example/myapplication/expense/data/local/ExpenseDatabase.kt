package com.example.myapplication.expense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.myapplication.expense.data.local.dao.MerchantMappingDao
import com.example.myapplication.expense.data.local.dao.MonthlyBudgetDao
import com.example.myapplication.expense.data.local.dao.ProcessedNotificationEventDao
import com.example.myapplication.expense.data.local.dao.TransactionDao
import com.example.myapplication.expense.data.local.entity.MerchantMappingEntity
import com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity
import com.example.myapplication.expense.data.local.entity.ProcessedNotificationEventEntity
import com.example.myapplication.expense.data.local.entity.TransactionEntity

@Database(
    entities = [
        TransactionEntity::class,
        ProcessedNotificationEventEntity::class,
        MerchantMappingEntity::class,
        MonthlyBudgetEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(ExpenseTypeConverters::class)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun processedNotificationEventDao(): ProcessedNotificationEventDao
    abstract fun merchantMappingDao(): MerchantMappingDao
    abstract fun monthlyBudgetDao(): MonthlyBudgetDao

    companion object {
        const val DATABASE_NAME = "money_saver_expense.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `monthly_budgets` (
                        `ledger` TEXT NOT NULL,
                        `yearMonth` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `limitVnd` INTEGER NOT NULL,
                        `alertLevel` TEXT NOT NULL,
                        PRIMARY KEY(`ledger`, `yearMonth`, `category`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
