package com.example.offlinechat.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Looper
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class P2pManager(private val context: Context, private val scope: CoroutineScope) {

    private val manager =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
    private val channel: WifiP2pManager.Channel =
        manager.initialize(context, Looper.getMainLooper(), null)

    private val _peers = MutableStateFlow<List<WifiP2pDevice>>(emptyList())
    val peers: StateFlow<List<WifiP2pDevice>> = _peers

    private val _incoming = MutableStateFlow<String?>(null)
    val incoming: StateFlow<String?> = _incoming

    private var writer: PrintWriter? = null
    private var serverSocket: ServerSocket? = null

    @SuppressLint("MissingPermission")
    fun discoverPeers() {
        manager.discoverPeers(channel, null)
        manager.requestPeers(channel) { list ->
            _peers.value = list.deviceList.toList()
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: WifiP2pDevice) {
        val config = WifiP2pConfig().apply { deviceAddress = device.deviceAddress }
        manager.connect(channel, config, null)
    }

    fun requestConnectionInfo(onInfo: (WifiP2pInfo) -> Unit) {
        manager.requestConnectionInfo(channel, onInfo)
    }

    fun startServer(port: Int = 8888) {
        scope.launch(Dispatchers.IO) {
            serverSocket = ServerSocket(port)
            val socket = serverSocket!!.accept()
            handleSocket(socket)
        }
    }

    fun connectToServer(host: String, port: Int = 8888) {
        scope.launch(Dispatchers.IO) {
            val socket = Socket()
            socket.connect(InetSocketAddress(host, port), 5000)
            handleSocket(socket)
        }
    }

    private fun handleSocket(socket: Socket) {
        writer = PrintWriter(socket.getOutputStream(), true)
        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
        scope.launch(Dispatchers.IO) {
            while (true) {
                val line = reader.readLine() ?: break
                _incoming.value = line
            }
        }
    }

    fun sendMessage(text: String) {
        scope.launch(Dispatchers.IO) {
            writer?.println(text)
        }
    }
}
