package com.example.myapplication.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.myapplication.expense.data.local.entity.MerchantMappingEntity
import com.example.myapplication.expense.domain.model.LedgerType
import kotlinx.coroutines.flow.Flow

@Dao
interface MerchantMappingDao {
    @Query(
        """
        SELECT * FROM merchant_mappings
        WHERE ledger = :ledger AND merchantKey = :merchantKey
        LIMIT 1
        """
    )
    suspend fun find(ledger: LedgerType, merchantKey: String): MerchantMappingEntity?

    @Query("SELECT * FROM merchant_mappings WHERE ledger = :ledger ORDER BY updatedAt DESC")
    fun observeByLedger(ledger: LedgerType): Flow<List<MerchantMappingEntity>>

    @Upsert
    suspend fun upsert(entity: MerchantMappingEntity)

    @Query("DELETE FROM merchant_mappings WHERE ledger = :ledger")
    suspend fun deleteAllByLedger(ledger: LedgerType): Int
}
