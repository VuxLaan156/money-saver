package com.example.myapplication.expense.di

import com.example.myapplication.expense.data.remote.AiClassificationCoordinator
import com.example.myapplication.expense.data.repository.LocalCategoryResolver
import com.example.myapplication.expense.data.repository.PostIngestionHook
import com.example.myapplication.expense.data.service.AndroidBudgetAlertNotifier
import com.example.myapplication.expense.data.service.AndroidDailyReportNotifier
import com.example.myapplication.expense.data.service.AndroidNotificationPermissionChecker
import com.example.myapplication.expense.data.service.AndroidTransactionFeedbackNotifier
import com.example.myapplication.expense.data.service.BankNotificationParser
import com.example.myapplication.expense.data.service.BudgetAlertNotifier
import com.example.myapplication.expense.data.service.DailyReportNotifier
import com.example.myapplication.expense.data.service.DefaultBankNotificationParser
import com.example.myapplication.expense.data.service.NotificationPermissionChecker
import com.example.myapplication.expense.data.service.TransactionFeedbackNotifier
import com.example.myapplication.expense.domain.usecase.ClassifyExpenseLocallyUseCase
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ExpenseServiceModule {

    @Binds
    @Singleton
    abstract fun bindBankNotificationParser(
        impl: DefaultBankNotificationParser,
    ): BankNotificationParser

    @Binds
    @Singleton
    abstract fun bindNotificationPermissionChecker(
        impl: AndroidNotificationPermissionChecker,
    ): NotificationPermissionChecker

    @Binds
    @Singleton
    abstract fun bindLocalCategoryResolver(
        impl: ClassifyExpenseLocallyUseCase,
    ): LocalCategoryResolver

    @Binds
    @Singleton
    abstract fun bindPostIngestionHook(
        impl: AiClassificationCoordinator,
    ): PostIngestionHook

    @Binds
    @Singleton
    abstract fun bindBudgetAlertNotifier(
        impl: AndroidBudgetAlertNotifier,
    ): BudgetAlertNotifier

    @Binds
    @Singleton
    abstract fun bindTransactionFeedbackNotifier(
        impl: AndroidTransactionFeedbackNotifier,
    ): TransactionFeedbackNotifier

    @Binds
    @Singleton
    abstract fun bindDailyReportNotifier(
        impl: AndroidDailyReportNotifier,
    ): DailyReportNotifier
}
