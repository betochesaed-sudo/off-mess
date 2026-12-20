package com.example.offlinechat.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.offlinechat.data.AppDatabase
import com.example.offlinechat.data.Message
import com.example.offlinechat.network.P2pManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Composable
fun ChatScreen() {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val db = remember { AppDatabase.getInstance(context) }
    val p2pScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    val p2p = remember { P2pManager(context, p2pScope) }

    val messages by db.messageDao().getAll().collectAsState(initial = emptyList())
    val peers by p2p.peers.collectAsState()
    val status by p2p.status.collectAsState()
    var input by remember { mutableStateOf("") }

    // درخواست دسترسی بر اساس نسخه اندروید
    val permissions = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(permissions)
    }

    // ثبت و لغو ثبت BroadcastReceiver مطابق چرخه عمر صفحه
    DisposableEffect(Unit) {
        p2p.register()
        onDispose {
            p2p.stop()
            p2p.unregister()
        }
    }

    // ذخیره هر پیام دریافتی در دیتابیس
    LaunchedEffect(Unit) {
        p2p.incoming.collect { text ->
            db.messageDao().insert(Message(text = text, isMine = false))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp)
    ) {
        Text(
            text = status,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(8.dp))

        Button(onClick = { p2p.discoverPeers() }) {
            Text("جستجوی گوشی‌ها")
        }

        peers.forEach { device ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = device.deviceName.ifBlank { device.deviceAddress },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Button(onClick = { p2p.connect(device) }) {
                    Text("اتصال")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages) { msg ->
                MessageBubble(text = msg.text, isMine = msg.isMine)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("پیام...") }
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (input.isNotBlank()) {
                    val text = input
                    input = ""
                    p2p.sendMessage(text)
                    uiScope.launch {
                        db.messageDao().insert(Message(text = text, isMine = true))
                    }
                }
            }) {
                Text("ارسال")
            }
        }
    }
}

@Composable
private fun MessageBubble(text: String, isMine: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Text(
            text = text,
            modifier = Modifier
                .background(
                    color = if (isMine) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(10.dp),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
