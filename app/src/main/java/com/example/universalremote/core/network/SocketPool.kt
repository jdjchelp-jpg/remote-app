package com.example.universalremote.core.network

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.InetSocketAddress
import java.net.Socket

class SocketPool(private val maxIdle:Int=4) {
 private val mutex=Mutex(); private val idle=ArrayDeque<Socket>()
 suspend fun acquire(host:String,port:Int,timeoutMs:Int=1200):Socket=mutex.withLock{val socket=idle.removeFirstOrNull()?.takeIf{!it.isClosed} ?: Socket();if(!socket.isConnected){socket.connect(InetSocketAddress(host,port),timeoutMs)};socket}
 suspend fun release(socket:Socket){mutex.withLock{if(socket.isClosed||idle.size>=maxIdle)socket.close() else idle.addLast(socket)}}
 suspend fun close(){mutex.withLock{idle.forEach{it.close()};idle.clear()}}
}
