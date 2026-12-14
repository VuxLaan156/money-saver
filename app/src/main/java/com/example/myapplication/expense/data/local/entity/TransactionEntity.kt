package com.example.myapplication.expense.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["ledger", "occurredAt"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey
    val id: String,
    val ledger: LedgerType,
    val origin: TransactionOrigin,
    val sourceId: String?,
    val eventFingerprint: String?,
    val direction: TransactionDirection,
    val amountVnd: Long,
    val occurredAt: Long,
    val description: String,
    val merchantKey: String?,
    val category: ExpenseCategory,
    val categorySource: CategorySource,
    val editVersion: Int,
)
