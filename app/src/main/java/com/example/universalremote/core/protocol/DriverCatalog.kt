package com.example.universalremote.core.protocol

import com.example.universalremote.core.model.ProtocolId
import com.example.universalremote.drivers.midea.MideaLanDriver
import com.example.universalremote.drivers.roku.RokuEcpDriver
import com.example.universalremote.drivers.samsung.SamsungTizenDriver
import com.example.universalremote.drivers.samsung.SamsungLegacyDriver
import com.example.universalremote.drivers.sony.SonyBraviaDriver
import com.example.universalremote.drivers.*

object DriverCatalog { fun forProtocol(id:ProtocolId):ProtocolDriver=when(id){ProtocolId.SAMSUNG_TIZEN->SamsungTizenDriver();ProtocolId.SAMSUNG_LEGACY->SamsungLegacyDriver();ProtocolId.ROKU->RokuEcpDriver();ProtocolId.SONY_IRCC->SonyBraviaDriver();ProtocolId.MIDEA_LAN->MideaLanDriver();ProtocolId.LG_WEBOS->LgWebOsDriver();ProtocolId.ANDROID_TV->AndroidTvRemoteDriver();ProtocolId.APPLE_TV->AppleTvDriver();ProtocolId.FIRE_TV->FireTvDriver();ProtocolId.VIZIO->VizioSmartCastDriver();ProtocolId.INFRARED->InfraredDriver();else->UnsupportedDriver(id)} }
