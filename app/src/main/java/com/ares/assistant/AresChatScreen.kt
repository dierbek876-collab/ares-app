package com.ares.assistant

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AresChatScreen(
    voiceText: String = "",
    onVoiceTextConsumed: () -> Unit = {},
    onVoiceClick: () -> Unit = {},
    onSendToBrain: suspend (List<AresMessage>, AresMode) -> String = { history, mode ->
        AresBrain.ask(history, mode).getOrElse { err ->
            "Ошибка: ${err.message ?: "не удалось получить ответ"}"
        }
    }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val bgColor = Color(0xFF0E101A)
    val barColor = Color(0xFF151828)
    val userBubble = Color(0xFF6C5CE7)
    val botBubble = Color(0xFF1E2235)

    var mode by remember { mutableStateOf(AresModeManager.getMode(context)) }
    var messages by remember {
        mutableStateOf(
            AresChatHistoryStore.load(context).map {
                AresMessage(text = it.text, fromUser = it.role == "user", timestamp = it.timestamp)
            }
        )
    }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || loading) return
        input = ""
        val userMsg = AresMessage(text = text, fromUser = true)
        val updated = messages + userMsg
        messages = updated
        AresChatHistoryStore.append(context, "user", text)
        loading = true

        scope.launch {
            val reply = try {
                onSendToBrain(updated, mode)
            } catch (e: Exception) {
                "Ошибка: ${e.message ?: "не удалось получить ответ"}"
            }
            messages = updated + AresMessage(text = reply, fromUser = false)
            AresChatHistoryStore.append(context, "assistant", reply)
            loading = false
        }
    }

    LaunchedEffect(voiceText) {
        if (voiceText.isNotBlank()) {
            val spoken = voiceText
            onVoiceTextConsumed()
            send(spoken)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) send(spoken)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = bgColor,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = barColor,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = { Text(text = "АРЕС · ${mode.title}") },
                actions = {
                    IconButton(onClick = {
                        messages = emptyList()
                        AresChatHistoryStore.clear(context)
                    }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Очистить")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (msg.fromUser) userBubble else botBubble,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                if (loading) {
                    item {
                        Text(
                            text = "АРЕС думает…",
                            color = Color(0xFFA0A6C3),
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    onVoiceClick()
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("ru", "RU"))
                    }
                    runCatching { speechLauncher.launch(intent) }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Голос",
                        tint = Color(0xFFA29BFE)
                    )
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Напиши АРЕСу…", color = Color(0xFF7F86A8)) },
                    shape = RoundedCornerShape(20.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = userBubble,
                        unfocusedBorderColor = Color(0xFF2E334D)
                    )
                )

                IconButton(onClick = { send(input) }) {
                    Icon(
                        imageVector = Icons.Rounded.Send,
                        contentDescription = "Отправить",
                        tint = Color(0xFFA29BFE)
                    )
                }
            }
        }
    }

    if (showSettings) {
        AresSettingsDialog(
            onDismiss = { showSettings = false },
            onSaved = { mode = AresModeManager.getMode(context) }
        )
    }
}
