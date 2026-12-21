package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts ORDER BY createdAtMillis ASC")
    fun observeContacts(): Flow<List<EmergencyContactEntity>>

    @Query("SELECT * FROM emergency_contacts ORDER BY createdAtMillis ASC")
    suspend fun getContactsOnce(): List<EmergencyContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: EmergencyContactEntity)

    @Query("DELETE FROM emergency_contacts WHERE id = :id")
    suspend fun deleteContactById(id: String)

    @Query("SELECT COUNT(*) FROM emergency_contacts")
    suspend fun countContacts(): Int
}

@Dao
interface AlertHistoryDao {
    @Query("SELECT * FROM alert_history ORDER BY timestampMillis DESC LIMIT 20")
    fun observeRecentHistory(): Flow<List<AlertHistoryEntity>>

    @Query("SELECT * FROM alert_history ORDER BY timestampMillis DESC LIMIT 20")
    suspend fun getRecentHistoryOnce(): List<AlertHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(record: AlertHistoryEntity): Long

    @Update
    suspend fun updateHistory(record: AlertHistoryEntity)

    @Query("SELECT * FROM alert_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AlertHistoryEntity?

    @Query(
        """
        DELETE FROM alert_history
        WHERE id NOT IN (
            SELECT id FROM alert_history ORDER BY timestampMillis DESC LIMIT 20
        )
        """
    )
    suspend fun pruneToLastTwenty()

    @Query("DELETE FROM alert_history")
    suspend fun clearAll()
}
