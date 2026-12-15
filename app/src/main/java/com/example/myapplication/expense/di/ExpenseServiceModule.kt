package com.example.myapplication.expense.di

import com.example.myapplication.expense.data.repository.DefaultLocalCategoryResolver
import com.example.myapplication.expense.data.repository.LocalCategoryResolver
import com.example.myapplication.expense.data.repository.NoOpPostIngestionHook
import com.example.myapplication.expense.data.repository.PostIngestionHook
import com.example.myapplication.expense.data.service.AndroidNotificationPermissionChecker
import com.example.myapplication.expense.data.service.BankNotificationParser
import com.example.myapplication.expense.data.service.DefaultBankNotificationParser
import com.example.myapplication.expense.data.service.NotificationPermissionChecker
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
        impl: DefaultLocalCategoryResolver,
    ): LocalCategoryResolver

    @Binds
    @Singleton
    abstract fun bindPostIngestionHook(
        impl: NoOpPostIngestionHook,
    ): PostIngestionHook
}
