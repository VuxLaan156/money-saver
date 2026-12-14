package com.example.myapplication.expense.data.local.entity

import androidx.room.Entity
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType

@Entity(
    tableName = "merchant_mappings",
    primaryKeys = ["ledger", "merchantKey"],
)
data class MerchantMappingEntity(
    val ledger: LedgerType,
    val merchantKey: String,
    val category: ExpenseCategory,
    val updatedAt: Long,
)
