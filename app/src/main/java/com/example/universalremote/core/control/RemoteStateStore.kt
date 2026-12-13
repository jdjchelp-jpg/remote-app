package com.example.universalremote.core.control

import com.example.universalremote.core.model.Device
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RemoteStateStore {
 private val _devices = MutableStateFlow<List<Device>>(emptyList())
 val devices: StateFlow<List<Device>> = _devices.asStateFlow()
 private val _active = MutableStateFlow<Device?>(null)
 val active: StateFlow<Device?> = _active.asStateFlow()
 fun setDevices(value:List<Device>){_devices.value=value;if(_active.value?.id !in value.map{it.id})_active.value=value.firstOrNull()}
 fun select(id:String){_active.value=_devices.value.firstOrNull{it.id==id}}
 fun clear(){_devices.value=emptyList();_active.value=null}
}
