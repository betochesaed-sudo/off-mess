package com.example.offlinechat.network

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import android.util.Base64
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class P2pManager(private val context: Context, private val scope: CoroutineScope) {

    companion object {
        const val PORT = 8888
    }

    private val manager =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
    private val channel: WifiP2pManager.Channel =
        manager.initialize(context, Looper.getMainLooper(), null)

    private val _peers = MutableStateFlow<List<WifiP2pDevice>>(emptyList())
    val peers: StateFlow<List<WifiP2pDevice>> = _peers.asStateFlow()

    private val _status = MutableStateFlow("قطع")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val incoming: SharedFlow<String> = _incoming.asSharedFlow()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var writer: PrintWriter? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers()
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION ->
                    manager.requestConnectionInfo(channel) { info -> onConnectionInfo(info) }
            }
        }
    }

    fun register() {
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
    }

    fun unregister() {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers() {
        manager.requestPeers(channel) { list ->
            _peers.value = list.deviceList.toList()
        }
    }

    @SuppressLint("MissingPermission")
    fun discoverPeers() {
        manager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _status.value = "در حال جستجوی گوشی‌ها"
            }

            override fun onFailure(reason: Int) {
                _status.value = "خطا در جستجو: کد $reason"
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connect(device: WifiP2pDevice) {
        val config = WifiP2pConfig().apply { deviceAddress = device.deviceAddress }
        _status.value = "در حال اتصال به ${device.deviceName}"
        manager.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                // نتیجه نهایی از طریق BroadcastReceiver می‌آید
            }

            override fun onFailure(reason: Int) {
                _status.value = "اتصال ناموفق: کد $reason"
            }
        })
    }

    private fun onConnectionInfo(info: WifiP2pInfo) {
        if (!info.groupFormed || socket != null) return

        if (info.isGroupOwner) {
            _status.value = "منتظر اتصال گوشی دیگر"
            startServer()
        } else {
            val host = info.groupOwnerAddress?.hostAddress ?: return
            connectToServer(host)
        }
    }

    private fun startServer() {
        scope.launch(Dispatchers.IO) {
            try {
                val server = ServerSocket(PORT)
                serverSocket = server
                val client = server.accept()
                server.close()
                serverSocket = null
                setSocket(client)
            } catch (e: Exception) {
                _status.value = "خطا در سرور: ${e.message}"
            }
        }
    }

    private fun connectToServer(host: String) {
        scope.launch(Dispatchers.IO) {
            var attempt = 0
            while (true) {
                try {
                    val s = Socket()
                    s.connect(InetSocketAddress(host, PORT), 5000)
                    setSocket(s)
                    return@launch
                } catch (e: IOException) {
                    attempt++
                    if (attempt >= 5) {
                        _status.value = "خطا در اتصال: ${e.message}"
                        return@launch
                    }
                    delay(1000)
                }
            }
        }
    }

    private fun setSocket(s: Socket) {
        socket = s
        writer = PrintWriter(s.getOutputStream(), true)
        _status.value = "متصل شد"

        scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    val text = String(Base64.decode(line, Base64.NO_WRAP), Charsets.UTF_8)
                    _incoming.emit(text)
                }
            } catch (_: Exception) {
            } finally {
                disconnectSocket()
            }
        }
    }

    fun sendMessage(text: String) {
        scope.launch(Dispatchers.IO) {
            val w = writer
            if (w == null) {
                _status.value = "هنوز به گوشی دیگر متصل نیستید"
                return@launch
            }
            val encoded = Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            w.println(encoded)
        }
    }

    private fun disconnectSocket() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
        writer = null
        _status.value = "قطع شد"
    }

    fun stop() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        disconnectSocket()
    }
}
