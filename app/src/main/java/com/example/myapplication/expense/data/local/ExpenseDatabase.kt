package com.example.myapplication.expense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.myapplication.expense.data.local.dao.MerchantMappingDao
import com.example.myapplication.expense.data.local.dao.ProcessedNotificationEventDao
import com.example.myapplication.expense.data.local.dao.TransactionDao
import com.example.myapplication.expense.data.local.entity.MerchantMappingEntity
import com.example.myapplication.expense.data.local.entity.ProcessedNotificationEventEntity
import com.example.myapplication.expense.data.local.entity.TransactionEntity

@Database(
    entities = [
        TransactionEntity::class,
        ProcessedNotificationEventEntity::class,
        MerchantMappingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(ExpenseTypeConverters::class)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun processedNotificationEventDao(): ProcessedNotificationEventDao
    abstract fun merchantMappingDao(): MerchantMappingDao

    companion object {
        const val DATABASE_NAME = "money_saver_expense.db"
    }
}
