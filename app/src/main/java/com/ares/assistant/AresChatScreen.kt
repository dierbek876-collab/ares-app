package com.ares.assistant

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun AresChatScreen(
    isListening: Boolean = false,
    voiceText: String = "",
    onVoiceTextConsumed: () -> Unit = {},
    onVoiceClick: () -> Unit = {},
    onSendToBrain: suspend (List<AresMessage>, AresMode) -> String = { history, mode ->
        withContext(Dispatchers.IO) {
            AresBrain.ask(history.lastOrNull()?.text.orEmpty(), mode.title)
        }
    }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val bgColor = Color(0xFF060E17)
    val botBubble = Color(0xFF0E1D2B)
    val userBubble = Color(0xFF056B82)
    val pillBg = Color(0xFF0F202E)
    val cyan = Color(0xFF15C8EC)
    val mutedText = Color(0xFF8EA8BA)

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

    fun queryDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
            } ?: "вложение"
        } catch (_: Exception) {
            "вложение"
        }
    }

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
                withContext(Dispatchers.IO) {
                    onSendToBrain(updated, mode)
                }
            } catch (e: Exception) {
                "Ошибка соединения: ${e.message ?: e.javaClass.simpleName}"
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

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            send("Прикреплено фото: ${queryDisplayName(uri)}")
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            send("Прикреплён файл: ${queryDisplayName(uri)}")
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "АРЕС",
                color = cyan,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showSettings = true }
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            )

            AresReactorCore(
                active = loading || isListening,
                modifier = Modifier
                    .size(116.dp)
                    .clickable { showSettings = true }
            )

            Text(
                text = "Очистить",
                color = mutedText,
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        messages = emptyList()
                        AresChatHistoryStore.clear(context)
                    }
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            )
        }

        Text(
            text = when {
                loading -> "Думаю…"
                isListening -> "Слушаю…"
                else -> "Готово"
            },
            color = mutedText,
            fontSize = 13.sp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 2.dp, bottom = 10.dp)
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        color = botBubble,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.widthIn(max = 300.dp)
                    ) {
                        Text(
                            text = "На связи. Пиши, диктуй голосом или прикрепляй фото и файлы.",
                            color = Color(0xFFE6F3F8),
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.fromUser) userBubble else botBubble,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.widthIn(max = 300.dp)
                    ) {
                        Text(
                            text = msg.text,
                            color = Color(0xFFEFF8FC),
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(pillBg)
                    .clickable { runCatching { photoLauncher.launch("image/*") } }
            ) {
                Text(text = "Фото", color = Color(0xFFE4F2F7), fontSize = 15.sp)
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(pillBg)
                    .clickable { runCatching { fileLauncher.launch(arrayOf("*/*")) } }
            ) {
                Text(text = "Файл", color = Color(0xFFE4F2F7), fontSize = 15.sp)
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(cyan)
                    .clickable {
                        onVoiceClick()
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("ru", "RU"))
                        }
                        runCatching { speechLauncher.launch(intent) }
                    }
            ) {
                Text(
                    text = "Голос",
                    color = Color(0xFF04131B),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Напиши Аресу…", color = Color(0xFF6B8596)) },
                shape = RoundedCornerShape(26.dp),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF091520),
                    unfocusedContainerColor = Color(0xFF091520),
                    focusedBorderColor = cyan,
                    unfocusedBorderColor = Color(0xFF1F384A)
                )
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A4E66))
                    .clickable { send(input) }
            ) {
                Text(
                    text = "→",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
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

@Composable
private fun AresReactorCore(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ares_core")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 2200 else 6500, easing = LinearEasing)
        ),
        label = "outer_ring"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 1600 else 4800, easing = LinearEasing)
        ),
        label = "inner_ring"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 650 else 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    Canvas(modifier = modifier) {
        val c = center
        val r = size.minDimension / 2f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x5518D4FA),
                    Color(0x225B7CFF),
                    Color.Transparent
                ),
                center = c,
                radius = r * pulse
            ),
            radius = r * pulse,
            center = c
        )

        rotate(degrees = outerAngle, pivot = c) {
            val d = r * 1.82f
            val tl = Offset(c.x - d / 2f, c.y - d / 2f)
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF6B6BFF),
                        Color(0xFF18D4FA),
                        Color(0xFF7BFFE9),
                        Color(0x0018D4FA)
                    ),
                    center = c
                ),
                startAngle = 15f,
                sweepAngle = 250f,
                useCenter = false,
                topLeft = tl,
                size = Size(d, d),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        rotate(degrees = innerAngle, pivot = c) {
            val d = r * 1.44f
            val tl = Offset(c.x - d / 2f, c.y - d / 2f)
            drawArc(
                color = Color(0xCC21D4FD),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = tl,
                size = Size(d, d),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            )
            drawCircle(
                color = Color(0x5547E5FF),
                radius = d / 2f,
                center = c,
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f), 0f)
                )
            )
        }

        drawCircle(
            color = Color(0xFF0A2436),
            radius = r * 0.54f,
            center = c
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE6FFFF),
                    Color(0xFF19D3FA),
                    Color(0xFF0A7E9E)
                ),
                center = c,
                radius = r * 0.30f * pulse
            ),
            radius = r * 0.28f * pulse,
            center = c
        )
    }
}
