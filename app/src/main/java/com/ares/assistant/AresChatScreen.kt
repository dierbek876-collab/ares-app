package com.ares.assistant

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

data class AresMessage(
    val fromUser: Boolean,
    val text: String
)

@Composable
fun AresChatScreen(
    isListening: Boolean,
    voiceText: String,
    onVoiceTextConsumed: () -> Unit,
    onVoiceClick: () -> Unit
) {
    val messages = remember { mutableStateListOf<AresMessage>() }
    var inputText by remember { mutableStateOf("") }

    fun sendMessage(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        messages.add(AresMessage(fromUser = true, text = clean))
        inputText = ""
        // Здесь подключается вызов AresBrain под точную сигнатуру из AresBrain.kt
    }

    LaunchedEffect(voiceText) {
        if (voiceText.isNotBlank()) {
            sendMessage(voiceText)
            onVoiceTextConsumed()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "АРЕС")
            TextButton(onClick = { messages.clear() }) {
                Text(text = "Очистить")
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.fromUser) Color(0xFF2B5278) else Color(0xFF232A34),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = msg.text,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(text = "Сообщение...") },
                singleLine = true
            )

            Spacer(modifier = Modifier.width(8.dp))

            AresVoiceLogoButton(
                isListening = isListening,
                onClick = onVoiceClick
            )

            Spacer(modifier = Modifier.width(6.dp))

            Button(onClick = { sendMessage(inputText) }) {
                Text(text = "ОК")
            }
        }
    }
}

@Composable
fun AresVoiceLogoButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isListening) 1.24f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "aresScale"
    )
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isListening) {
        if (isListening) {
            rotation.animateTo(
                targetValue = rotation.value - 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1400, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        } else {
            rotation.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200)
            )
        }
    }

    Image(
        painter = painterResource(id = R.drawable.ic_ares_foreground),
        contentDescription = "Голосовой ввод АРЕС",
        modifier = modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = rotation.value
            }
            .clickable { onClick() }
    )
}
