package com.example.data

import com.example.model.RemoteLayoutStyle
import com.example.model.RemoteProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RemoteProfileRepository(
    private val dao: RemoteProfileDao
) {
    val profiles: Flow<List<RemoteProfile>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun getProfile(id: Long): RemoteProfile? = dao.getById(id)?.toDomain()

    suspend fun saveProfile(profile: RemoteProfile): Long {
        return if (profile.id == 0L) {
            dao.insert(profile.toEntity())
        } else {
            dao.update(profile.toEntity())
            profile.id
        }
    }

    suspend fun deleteProfile(id: Long) {
        dao.deleteById(id)
    }

    suspend fun updatePreferredLayout(profileId: Long, layout: RemoteLayoutStyle) {
        dao.updatePreferredLayout(profileId, layout.name)
    }

    suspend fun updateCredentials(
        profileId: Long,
        authToken: String?,
        clientKey: String?,
        fingerprint: String?
    ) {
        dao.updateCredentials(
            id = profileId,
            authToken = authToken,
            clientKey = clientKey,
            fingerprint = fingerprint,
            connectedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateDiagnosticSummary(profileId: Long, summary: String) {
        dao.updateDiagnosticSummary(profileId, summary)
    }
}
