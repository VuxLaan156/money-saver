package com.example.myapplication.expense.data.local

import com.example.myapplication.expense.data.local.entity.MerchantMappingEntity
import com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity
import com.example.myapplication.expense.data.local.entity.TransactionEntity
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.Transaction

fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    ledger = ledger,
    origin = origin,
    sourceId = sourceId,
    eventFingerprint = eventFingerprint,
    direction = direction,
    amountVnd = amountVnd,
    occurredAt = occurredAt,
    description = description,
    merchantKey = merchantKey,
    category = category,
    categorySource = categorySource,
    editVersion = editVersion,
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    ledger = ledger,
    origin = origin,
    sourceId = sourceId,
    eventFingerprint = eventFingerprint,
    direction = direction,
    amountVnd = amountVnd,
    occurredAt = occurredAt,
    description = description,
    merchantKey = merchantKey,
    category = category,
    categorySource = categorySource,
    editVersion = editVersion,
)

fun MerchantMappingEntity.toDomain(): MerchantMapping = MerchantMapping(
    ledger = ledger,
    merchantKey = merchantKey,
    category = category,
    updatedAt = updatedAt,
)

fun MerchantMapping.toEntity(): MerchantMappingEntity = MerchantMappingEntity(
    ledger = ledger,
    merchantKey = merchantKey,
    category = category,
    updatedAt = updatedAt,
)

fun MonthlyBudgetEntity.toDomain(): MonthlyBudget = MonthlyBudget(
    ledger = ledger,
    yearMonth = yearMonth,
    category = category,
    limitVnd = limitVnd,
    alertLevel = alertLevel,
)

fun MonthlyBudget.toEntity(): MonthlyBudgetEntity = MonthlyBudgetEntity(
    ledger = ledger,
    yearMonth = yearMonth,
    category = category,
    limitVnd = limitVnd,
    alertLevel = alertLevel,
)
