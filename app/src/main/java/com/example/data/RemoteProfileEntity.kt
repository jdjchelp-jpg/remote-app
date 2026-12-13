package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.DeviceFormFactor
import com.example.model.DevicePlatform
import com.example.model.RemoteLayoutStyle
import com.example.model.RemoteProfile

@Entity(tableName = "remote_profiles")
data class RemoteProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val platformName: String,
    val formFactorName: String,
    val hostIp: String,
    val port: Int,
    val secondaryPort: Int?,
    val macAddress: String,
    val modelName: String,
    val preferredLayoutName: String,
    val authToken: String?,
    val clientKey: String?,
    val tlsCertFingerprint: String?,
    val adbFallbackEnabled: Boolean,
    val wakeOnLanEnabled: Boolean,
    val linkedTvProfileId: Long?,
    val customMappingsCsv: String,
    val favoriteActionIdsCsv: String,
    val lastConnectedAtMs: Long,
    val lastDiagnosticSummary: String
)

fun RemoteProfileEntity.toDomain(): RemoteProfile {
    val platform = DevicePlatform.entries.firstOrNull { it.name == platformName }
        ?: DevicePlatform.SAMSUNG_TIZEN
    val formFactor = DeviceFormFactor.entries.firstOrNull { it.name == formFactorName }
        ?: DeviceFormFactor.TV_DISPLAY
    val layout = RemoteLayoutStyle.entries.firstOrNull { it.name == preferredLayoutName }
        ?: RemoteLayoutStyle.COMPACT_MODERN
    val mappings = customMappingsCsv
        .split(";")
        .mapNotNull { entry ->
            val parts = entry.split("=", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                parts[0] to parts[1]
            } else {
                null
            }
        }
        .toMap()
    val favorites = favoriteActionIdsCsv
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    return RemoteProfile(
        id = id,
        name = name,
        platform = platform,
        formFactor = formFactor,
        hostIp = hostIp,
        port = port,
        secondaryPort = secondaryPort,
        macAddress = macAddress,
        modelName = modelName,
        preferredLayout = layout,
        authToken = authToken,
        clientKey = clientKey,
        tlsCertFingerprint = tlsCertFingerprint,
        adbFallbackEnabled = adbFallbackEnabled,
        wakeOnLanEnabled = wakeOnLanEnabled,
        linkedTvProfileId = linkedTvProfileId,
        customMappings = mappings,
        favoriteActionIds = favorites,
        lastConnectedAtMs = lastConnectedAtMs,
        lastDiagnosticSummary = lastDiagnosticSummary
    )
}

fun RemoteProfile.toEntity(): RemoteProfileEntity {
    val mappingsCsv = customMappings.entries.joinToString(";") { (k, v) -> "$k=$v" }
    val favoritesCsv = favoriteActionIds.joinToString(",")
    return RemoteProfileEntity(
        id = id,
        name = name,
        platformName = platform.name,
        formFactorName = formFactor.name,
        hostIp = hostIp,
        port = port,
        secondaryPort = secondaryPort,
        macAddress = macAddress,
        modelName = modelName,
        preferredLayoutName = preferredLayout.name,
        authToken = authToken,
        clientKey = clientKey,
        tlsCertFingerprint = tlsCertFingerprint,
        adbFallbackEnabled = adbFallbackEnabled,
        wakeOnLanEnabled = wakeOnLanEnabled,
        linkedTvProfileId = linkedTvProfileId,
        customMappingsCsv = mappingsCsv,
        favoriteActionIdsCsv = favoritesCsv,
        lastConnectedAtMs = lastConnectedAtMs,
        lastDiagnosticSummary = lastDiagnosticSummary
    )
}
