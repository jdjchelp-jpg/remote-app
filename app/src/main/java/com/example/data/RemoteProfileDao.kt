package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RemoteProfileDao {
    @Query("SELECT * FROM remote_profiles ORDER BY lastConnectedAtMs DESC, id ASC")
    fun observeAll(): Flow<List<RemoteProfileEntity>>

    @Query("SELECT * FROM remote_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RemoteProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RemoteProfileEntity): Long

    @Update
    suspend fun update(entity: RemoteProfileEntity)

    @Query("DELETE FROM remote_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE remote_profiles SET preferredLayoutName = :layoutName WHERE id = :id")
    suspend fun updatePreferredLayout(id: Long, layoutName: String)

    @Query(
        "UPDATE remote_profiles SET authToken = :authToken, clientKey = :clientKey, tlsCertFingerprint = :fingerprint, lastConnectedAtMs = :connectedAt WHERE id = :id"
    )
    suspend fun updateCredentials(
        id: Long,
        authToken: String?,
        clientKey: String?,
        fingerprint: String?,
        connectedAt: Long
    )

    @Query("UPDATE remote_profiles SET lastDiagnosticSummary = :summary WHERE id = :id")
    suspend fun updateDiagnosticSummary(id: Long, summary: String)
}
