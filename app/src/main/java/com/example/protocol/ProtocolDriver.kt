package com.example.protocol

import com.example.model.DeviceDiagnosticReport
import com.example.model.DevicePlatform
import com.example.model.KeyEventPhase
import com.example.model.PairingChallenge
import com.example.model.RemoteAction
import com.example.model.RemoteProfile

sealed interface DriverConnectResult {
    data class Connected(
        val detail: String,
        val updatedToken: String? = null,
        val updatedClientKey: String? = null,
        val updatedTlsFingerprint: String? = null,
        val resolvedPort: Int? = null,
        val verifiedControl: Boolean = true
    ) : DriverConnectResult

    data class PairingRequired(
        val challenge: PairingChallenge,
        val observedTlsFingerprint: String? = null,
        val resolvedPort: Int? = null
    ) : DriverConnectResult

    data class DiscoveredUncontrollable(
        val reason: String
    ) : DriverConnectResult

    data class Failed(
        val reason: String
    ) : DriverConnectResult
}

sealed interface DriverCommandResult {
    data class Sent(val detail: String = "OK") : DriverCommandResult
    data class Unsupported(val reason: String) : DriverCommandResult
    data class Failed(val reason: String, val requiresReconnect: Boolean = false) : DriverCommandResult
}

interface ProtocolDriver {
    val platform: DevicePlatform

    fun buildActions(profile: RemoteProfile): List<RemoteAction>

    suspend fun connect(profile: RemoteProfile): DriverConnectResult

    suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult

    suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase = KeyEventPhase.CLICK
    ): DriverCommandResult

    suspend fun sendText(profile: RemoteProfile, text: String): DriverCommandResult =
        DriverCommandResult.Unsupported("${platform.displayName} does not support direct text input")

    suspend fun sendPointerDelta(profile: RemoteProfile, dx: Float, dy: Float): DriverCommandResult =
        DriverCommandResult.Unsupported("${platform.displayName} uses D-pad navigation instead of pointer coordinates")

    suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport

    suspend fun disconnect()
}
