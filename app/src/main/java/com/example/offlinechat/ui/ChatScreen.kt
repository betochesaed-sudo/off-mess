package com.example.offlinechat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.offlinechat.data.AppDatabase
import com.example.offlinechat.data.Message
import com.example.offlinechat.network.P2pManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect

@Composable
fun ChatScreen() {
    val context = LocalContext.current
    val scope = remember { CoroutineScope(SupervisorJob()) }
    val db = remember { AppDatabase.getInstance(context) }
    val p2p = remember { P2pManager(context, scope) }

    val messages by db.messageDao().getAll().collectAsState(initial = emptyList())
    val incoming by p2p.incoming.collectAsState()
    var input by remember { mutableStateOf("") }

    LaunchedEffect(incoming) {
        val text = incoming ?: return@LaunchedEffect
        db.messageDao().insert(Message(text = text, isMine = false))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp)
    ) {
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages) { msg ->
                Text(
                    text = msg.text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("پیام...") }
            )
            Button(onClick = {
                if (input.isNotBlank()) {
                    val text = input
                    input = ""
                    p2p.sendMessage(text)
                    scope.launch { db.messageDao().insert(Message(text = text, isMine = true)) }
                }
            }) {
                Text("ارسال")
            }
        }
    }
}
