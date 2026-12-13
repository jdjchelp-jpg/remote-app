package com.example

import com.example.model.ActionSupport
import com.example.model.DevicePlatform
import com.example.model.DriverSupportTier
import com.example.model.RemoteLayoutStyle
import com.example.model.RemoteProfile
import com.example.network.LocalNetworkManager
import com.example.protocol.UnifiedRemoteCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun unifiedCatalog_separatesNativeMappedAndUnsupportedActions() {
        val samsungJProfile = RemoteProfile(
            name = "UN43J5200",
            platform = DevicePlatform.SAMSUNG_LEGACY,
            hostIp = "192.168.1.25",
            port = 55000,
            customMappings = mapOf("history" to "menu")
        )
        val legacyActions = UnifiedRemoteCatalog.buildActionsForPlatform(
            DevicePlatform.SAMSUNG_LEGACY,
            samsungJProfile
        ).associateBy { it.id }

        assertEquals(ActionSupport.NATIVE, legacyActions.getValue("power").support)
        assertEquals(ActionSupport.MAPPED, legacyActions.getValue("history").support)

        val rokuActions = UnifiedRemoteCatalog.buildActionsForPlatform(
            DevicePlatform.ROKU,
            samsungJProfile.copy(platform = DevicePlatform.ROKU, customMappings = emptyMap())
        ).associateBy { it.id }

        assertEquals(ActionSupport.UNSUPPORTED, rokuActions.getValue("e_manual").support)
        assertEquals(ActionSupport.MAPPED, rokuActions.getValue("menu").support)
    }

    @Test
    fun vegaOs_blocksAllControlCommandsUntilVerified() {
        val vegaProfile = RemoteProfile(
            name = "Fire Stick 4K Select",
            platform = DevicePlatform.VEGA_OS,
            hostIp = "192.168.1.99",
            port = 8080
        )
        val actions = UnifiedRemoteCatalog.buildActionsForPlatform(
            DevicePlatform.VEGA_OS,
            vegaProfile
        )
        assertTrue(DevicePlatform.VEGA_OS.isExperimental)
        assertEquals(DriverSupportTier.DISCOVERY_ONLY, DevicePlatform.VEGA_OS.driverSupportTier)
        assertTrue(actions.all { it.support == ActionSupport.UNSUPPORTED })
    }

    @Test
    fun platformRegistry_includesAllElevenNetworkDriversAndPorts() {
        val drivers = DevicePlatform.networkDrivers
        assertEquals(11, drivers.size)

        assertEquals(8002, DevicePlatform.SAMSUNG_TIZEN.defaultPort)
        assertEquals(8001, DevicePlatform.SAMSUNG_TIZEN.secondaryPort)
        assertEquals("HTTP :8000 · WS :8001 · WSS :8002", DevicePlatform.SAMSUNG_TIZEN.protocolEndpointsLabel)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.SAMSUNG_TIZEN.driverSupportTier)

        assertEquals(55000, DevicePlatform.SAMSUNG_LEGACY.defaultPort)
        assertEquals(DriverSupportTier.EXPERIMENTAL, DevicePlatform.SAMSUNG_LEGACY.driverSupportTier)

        assertEquals(6466, DevicePlatform.ANDROID_TV.defaultPort)
        assertEquals(6467, DevicePlatform.ANDROID_TV.secondaryPort)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.ANDROID_TV.driverSupportTier)

        assertEquals(8080, DevicePlatform.FIRE_OS_LAN.defaultPort)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.FIRE_OS_LAN.driverSupportTier)
        assertFalse(DevicePlatform.FIRE_OS_LAN.isExperimental)

        assertEquals(5555, DevicePlatform.FIRE_OS_ADB.defaultPort)
        assertEquals(DriverSupportTier.EXPERIMENTAL, DevicePlatform.FIRE_OS_ADB.driverSupportTier)

        assertTrue(DevicePlatform.VEGA_OS.isExperimental)
        assertEquals(DriverSupportTier.DISCOVERY_ONLY, DevicePlatform.VEGA_OS.driverSupportTier)

        assertEquals(80, DevicePlatform.SONY_BRAVIA.defaultPort)
        assertEquals(50002, DevicePlatform.SONY_BRAVIA.secondaryPort)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.SONY_BRAVIA.driverSupportTier)

        assertEquals(3001, DevicePlatform.LG_WEBOS.defaultPort)
        assertEquals(3000, DevicePlatform.LG_WEBOS.secondaryPort)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.LG_WEBOS.driverSupportTier)

        assertEquals(36667, DevicePlatform.APPLE_TV.defaultPort)
        assertEquals(55523, DevicePlatform.APPLE_TV.secondaryPort)
        assertEquals(DriverSupportTier.EXPERIMENTAL, DevicePlatform.APPLE_TV.driverSupportTier)

        assertEquals(8060, DevicePlatform.ROKU.defaultPort)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.ROKU.driverSupportTier)

        assertEquals(7345, DevicePlatform.VIZIO_SMARTCAST.defaultPort)
        assertEquals(9000, DevicePlatform.VIZIO_SMARTCAST.secondaryPort)
        assertEquals(DriverSupportTier.SUPPORTED, DevicePlatform.VIZIO_SMARTCAST.driverSupportTier)
    }

    @Test
    fun remoteLayoutStyle_exposesCompactAndFullModes() {
        assertEquals("Compact", RemoteLayoutStyle.COMPACT_MODERN.label)
        assertEquals("Full", RemoteLayoutStyle.FULL_CLASSIC.label)
    }

    @Test
    fun hostSanitization_handlesSchemesPathsBracketsAndIpv6ScopeIds() {
        assertEquals("192.168.1.42", LocalNetworkManager.sanitizeHostForInet("  http://192.168.1.42/api/v2/  "))
        assertEquals("192.168.1.42", LocalNetworkManager.sanitizeHostForInet("https://192.168.1.42"))
        assertEquals("fe80::1", LocalNetworkManager.sanitizeHostForInet("[fe80::1%wlan0]"))
        assertEquals("", LocalNetworkManager.sanitizeHostForInet("   "))

        assertEquals("192.168.1.42", LocalNetworkManager.formatHostForUrl("192.168.1.42"))
        assertEquals("[fe80::1]", LocalNetworkManager.formatHostForUrl("fe80::1%wlan0"))
        assertEquals("[2001:db8::1]", LocalNetworkManager.formatHostForUrl("[2001:db8::1]"))
        assertEquals("", LocalNetworkManager.formatHostForUrl("  "))
    }
}
