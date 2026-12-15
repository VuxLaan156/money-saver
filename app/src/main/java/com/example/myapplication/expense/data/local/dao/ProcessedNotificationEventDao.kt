package com.example.myapplication.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.myapplication.expense.data.local.entity.ProcessedNotificationEventEntity
import com.example.myapplication.expense.domain.model.LedgerType

@Dao
interface ProcessedNotificationEventDao {
    /**
     * Returns rowId != -1L when inserted for the first time, or -1L when ignored as duplicate.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ProcessedNotificationEventEntity): Long

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM processed_notification_events
            WHERE ledger = :ledger AND sourceId = :sourceId AND eventFingerprint = :eventFingerprint
        )
        """
    )
    suspend fun exists(ledger: LedgerType, sourceId: String, eventFingerprint: String): Boolean

    @Query("DELETE FROM processed_notification_events WHERE ledger = :ledger")
    suspend fun deleteAllByLedger(ledger: LedgerType): Int
}
