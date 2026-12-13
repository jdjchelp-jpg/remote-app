package com.example.protocol

import com.example.model.DevicePlatform
import com.example.network.LocalNetworkManager
import com.example.protocol.drivers.AndroidTvRemoteDriver
import com.example.protocol.drivers.AppleTvDriver
import com.example.protocol.drivers.FireTvAdbDriver
import com.example.protocol.drivers.FireTvLanDriver
import com.example.protocol.drivers.IrBlasterDriver
import com.example.protocol.drivers.LgWebOsDriver
import com.example.protocol.drivers.RokuDriver
import com.example.protocol.drivers.SamsungDriverRegistry
import com.example.protocol.drivers.SonyBraviaDriver
import com.example.protocol.drivers.VegaOsExperimentalDriver
import com.example.protocol.drivers.VizioSmartCastDriver

/**
 * Central registry routing each DevicePlatform to its dedicated protocol driver.
 */
class ProtocolDriverRegistry(
    networkManager: LocalNetworkManager
) {
    private val samsungRegistry = SamsungDriverRegistry(networkManager)

    private val drivers: Map<DevicePlatform, ProtocolDriver> = mapOf(
        DevicePlatform.SAMSUNG_LEGACY to samsungRegistry.legacyDriver,
        DevicePlatform.SAMSUNG_TIZEN to samsungRegistry.tizenDriver,
        DevicePlatform.ANDROID_TV to AndroidTvRemoteDriver(networkManager),
        DevicePlatform.FIRE_OS_LAN to FireTvLanDriver(networkManager),
        DevicePlatform.FIRE_OS_ADB to FireTvAdbDriver(networkManager),
        DevicePlatform.VEGA_OS to VegaOsExperimentalDriver(networkManager),
        DevicePlatform.SONY_BRAVIA to SonyBraviaDriver(networkManager),
        DevicePlatform.LG_WEBOS to LgWebOsDriver(networkManager),
        DevicePlatform.APPLE_TV to AppleTvDriver(networkManager),
        DevicePlatform.ROKU to RokuDriver(networkManager),
        DevicePlatform.VIZIO_SMARTCAST to VizioSmartCastDriver(networkManager),
        DevicePlatform.IR_BLASTER to IrBlasterDriver(networkManager)
    )

    fun driverFor(platform: DevicePlatform): ProtocolDriver =
        drivers.getValue(platform)

    suspend fun disconnectAll() {
        drivers.values.forEach { runCatching { it.disconnect() } }
    }
}
