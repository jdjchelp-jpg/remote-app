package com.example.universalremote.core.model

enum class DeviceCategory { TV, STREAMING_STICK, AIR_CONDITIONER }
enum class ProtocolId { SAMSUNG_TIZEN, SAMSUNG_LEGACY, SONY_IRCC, LG_WEBOS, ANDROID_TV, APPLE_TV, FIRE_TV, MIDEA_LAN, ROKU, VIZIO, INFRARED }
enum class DiagnosticStage { DISCOVERY, PORT_PROBE, TCP_CONNECTION, TLS_HANDSHAKE, PAIRING_AUTH, COMMAND_SEND }
data class DeviceCapabilities(val power:Boolean=false,val navigation:Boolean=false,val volume:Boolean=false,val mute:Boolean=false,val channel:Boolean=false,val inputSwitching:Boolean=false,val textInput:Boolean=false,val keyboard:Boolean=false,val pointer:Boolean=false,val appLaunching:Boolean=false,val mediaControls:Boolean=false,val wakeOnLan:Boolean=false)
data class Device(val id:String,val name:String,val category:DeviceCategory,val protocol:ProtocolId,val host:String,val port:Int?,val capabilities:DeviceCapabilities=DeviceCapabilities())
data class DiagnosticResult(val stage:DiagnosticStage,val success:Boolean,val detail:String,val remedy:String?=null)
