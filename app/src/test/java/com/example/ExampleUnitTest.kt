package com.example

import com.example.model.ActionSupport
import com.example.model.DevicePlatform
import com.example.model.RemoteProfile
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
        assertTrue(actions.all { it.support == ActionSupport.UNSUPPORTED })
    }

    @Test
    fun platformRegistry_separatesSamsungAndFireOsDrivers() {
        assertEquals(55000, DevicePlatform.SAMSUNG_LEGACY.defaultPort)
        assertEquals(8002, DevicePlatform.SAMSUNG_TIZEN.defaultPort)
        assertEquals(8001, DevicePlatform.SAMSUNG_TIZEN.secondaryPort)
        assertEquals(8080, DevicePlatform.FIRE_OS_LAN.defaultPort)
        assertEquals(5555, DevicePlatform.FIRE_OS_ADB.defaultPort)
        assertEquals(7345, DevicePlatform.VIZIO_SMARTCAST.defaultPort)
        assertEquals(9000, DevicePlatform.VIZIO_SMARTCAST.secondaryPort)
        assertFalse(DevicePlatform.FIRE_OS_LAN.isExperimental)
        assertTrue(DevicePlatform.VEGA_OS.isExperimental)
    }
}
