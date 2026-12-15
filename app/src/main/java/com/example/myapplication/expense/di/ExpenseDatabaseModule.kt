package com.example.myapplication.expense.di

import android.content.Context
import androidx.room.Room
import com.example.myapplication.expense.data.local.ExpenseDatabase
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.SharedPrefsExpenseSettingsStore
import com.example.myapplication.expense.data.local.SharedPrefsUiPreferencesStore
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.local.dao.MerchantMappingDao
import com.example.myapplication.expense.data.local.dao.MonthlyBudgetDao
import com.example.myapplication.expense.data.local.dao.ProcessedNotificationEventDao
import com.example.myapplication.expense.data.local.dao.TransactionDao
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.LocalExpenseRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ExpenseDatabaseModule {

    @Provides
    @Singleton
    fun provideExpenseDatabase(
        @ApplicationContext context: Context,
    ): ExpenseDatabase = Room.databaseBuilder(
        context,
        ExpenseDatabase::class.java,
        ExpenseDatabase.DATABASE_NAME,
    )
        .addMigrations(ExpenseDatabase.MIGRATION_1_2)
        .build()

    @Provides
    fun provideTransactionDao(database: ExpenseDatabase): TransactionDao =
        database.transactionDao()

    @Provides
    fun provideProcessedNotificationEventDao(
        database: ExpenseDatabase,
    ): ProcessedNotificationEventDao = database.processedNotificationEventDao()

    @Provides
    fun provideMerchantMappingDao(database: ExpenseDatabase): MerchantMappingDao =
        database.merchantMappingDao()

    @Provides
    fun provideMonthlyBudgetDao(database: ExpenseDatabase): MonthlyBudgetDao =
        database.monthlyBudgetDao()

    @Provides
    @Singleton
    fun provideExpenseSettingsStore(
        @ApplicationContext context: Context,
    ): ExpenseSettingsStore = SharedPrefsExpenseSettingsStore(context)

    @Provides
    @Singleton
    fun provideUiPreferencesStore(
        @ApplicationContext context: Context,
    ): UiPreferencesStore = SharedPrefsUiPreferencesStore(context)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExpenseRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindExpenseRepository(
        impl: LocalExpenseRepository,
    ): ExpenseRepository
}
