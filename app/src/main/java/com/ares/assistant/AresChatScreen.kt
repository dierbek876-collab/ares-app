package com.ares.assistant

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

data class AresMessage(
    val fromUser: Boolean,
    val text: String
)

private val BgDark = Color(0xFF060E17)
private val CardDark = Color(0xFF101B29)
private val UserBubble = Color(0xFF007693)
private val AccentCyan = Color(0xFF16C2E8)
private val AccentBlue = Color(0xFF4F6BFF)
private val TextMuted = Color(0xFF8EA1B4)

@Composable
fun AresChatScreen(
    isListening: Boolean,
    voiceText: String,
    onVoiceTextConsumed: () -> Unit,
    onVoiceClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = remember {
        mutableStateListOf(
            AresMessage(
                fromUser = false,
                text = "На связи. Пиши, диктуй голосом или прикрепляй фото и файлы."
            )
        )
    }
    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var attachedImageBase64 by remember { mutableStateOf<String?>(null) }
    var attachedFileText by remember { mutableStateOf<String?>(null) }
    var attachmentLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        AresVoice.init(context)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeUriToBase64(context, uri) }
                if (encoded != null) {
                    attachedImageBase64 = encoded
                    attachmentLabel = "Фото: ${queryDisplayName(context, uri)}"
                } else {
                    messages.add(AresMessage(fromUser = false, text = "Не удалось прочитать фото."))
                }
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) { readTextFromUri(context, uri) }
                if (!text.isNullOrBlank()) {
                    attachedFileText = text
                    attachmentLabel = "Файл: ${queryDisplayName(context, uri)}"
                } else {
                    messages.add(AresMessage(fromUser = false, text = "Файл пустой или не текстовый."))
                }
            }
        }
    }

    

    fun sendMessage(raw: String) {
        val clean = raw.trim()
        val img = attachedImageBase64
        val doc = attachedFileText
        val label = attachmentLabel
        if ((clean.isEmpty() && img == null && doc == null) || isThinking) return

        val preview = buildString {
            if (label != null) append("[$label]\n")
            if (clean.isNotEmpty()) append(clean) else append("Разбери вложение")
        }
        AresVoice.stop()
        messages.add(AresMessage(fromUser = true, text = preview))
        inputText = ""
        attachedImageBase64 = null
        attachedFileText = null
        attachmentLabel = null
        isThinking = true
        scope.launch {
            val reply = withContext(Dispatchers.IO) {
                AresBrain.ask(
                    userText = clean,
                    imageBase64 = img,
                    fileText = doc
                )
            }
            messages.add(AresMessage(fromUser = false, text = reply))
            AresVoice.speak(context, reply)
            isThinking = false
        }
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
            .background(BgDark)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Text(
                text = "АРЕС",
                color = AccentCyan,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            AresOrbIndicator(
                isListening = isListening || isThinking,
                onClick = {
                    AresVoice.stop()
                    onVoiceClick()
                },
                modifier = Modifier.align(Alignment.Center)
            )

            TextButton(
                onClick = {
                    AresVoice.stop()
                    messages.clear()
                    attachedImageBase64 = null
                    attachedFileText = null
                    attachmentLabel = null
                    AresBrain.clearHistory()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Text(text = "Очистить", color = TextMuted, fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = when {
                isListening -> "Слушаю..."
                isThinking -> "Думаю..."
                else -> "Готово"
            },
            color = if (isListening || isThinking) AccentCyan else TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.fromUser) UserBubble else CardDark,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text(
                            text = msg.text,
                            color = Color.White,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                        )
                    }
                }
            }
        }

        if (attachmentLabel != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Прикреплено — $attachmentLabel (нажми, чтобы убрать)",
                color = AccentCyan,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        attachedImageBase64 = null
                        attachedFileText = null
                        attachmentLabel = null
                    }
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CardDark),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(text = "Фото", color = Color.White, fontSize = 14.sp)
            }

            Button(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = CardDark),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(text = "Файл", color = Color.White, fontSize = 14.sp)
            }

            Button(
                onClick = {
                    AresVoice.stop()
                    onVoiceClick()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isListening) AccentBlue else AccentCyan
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = if (isListening) "Стоп" else "Голос",
                    color = Color(0xFF04131C),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(text = "Напиши Аресу...", color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = AccentCyan,
                    unfocusedBorderColor = Color(0xFF233245),
                    focusedContainerColor = Color(0xFF0B1420),
                    unfocusedContainerColor = Color(0xFF0B1420),
                    cursorColor = AccentCyan
                )
            )

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = { sendMessage(inputText) },
                colors = ButtonDefaults.buttonColors(containerColor = UserBubble),
                shape = CircleShape,
                modifier = Modifier.size(48.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(text = "→", color = Color.White, fontSize = 20.sp)
            }
        }
    }
}

@Composable
fun AresOrbIndicator(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ares_core")
    val spinDuration = if (isListening) 1600 else 5200

    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = spinDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer"
    )

    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (spinDuration * 0.7f).toInt(),
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = if (isListening) 1.08f else 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isListening) 650 else 1800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val primaryGlow = if (isListening) Color(0xFF00F0FF) else Color(0xFF38BDF8)
    val accentGlow = if (isListening) Color(0xFF60A5FA) else Color(0xFF1D4ED8)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(124.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.size(124.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = if (isListening) 0.48f else 0.25f),
                        accentGlow.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * pulse
                ),
                radius = baseRadius * pulse,
                center = center
            )

            rotate(outerAngle, pivot = center) {
                val inset = baseRadius * 0.14f
                val arcSize = Size((baseRadius - inset) * 2f, (baseRadius - inset) * 2f)
                val topLeft = Offset(center.x - arcSize.width / 2f, center.y - arcSize.height / 2f)
                val stroke = Stroke(width = baseRadius * 0.055f, cap = StrokeCap.Round)
                drawArc(primaryGlow, 0f, 85f, false, topLeft, arcSize, style = stroke)
                drawArc(accentGlow, 120f, 85f, false, topLeft, arcSize, style = stroke)
                drawArc(primaryGlow, 240f, 85f, false, topLeft, arcSize, style = stroke)
            }

            rotate(innerAngle, pivot = center) {
                val inset = baseRadius * 0.34f
                val arcSize = Size((baseRadius - inset) * 2f, (baseRadius - inset) * 2f)
                val topLeft = Offset(center.x - arcSize.width / 2f, center.y - arcSize.height / 2f)
                val stroke = Stroke(width = baseRadius * 0.04f, cap = StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.9f), 20f, 110f, false, topLeft, arcSize, style = stroke)
                drawArc(primaryGlow.copy(alpha = 0.85f), 200f, 110f, false, topLeft, arcSize, style = stroke)
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, primaryGlow, Color.Transparent),
                    center = center,
                    radius = baseRadius * 0.32f * pulse
                ),
                radius = baseRadius * 0.32f * pulse,
                center = center
            )
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0)
                if (!name.isNullOrBlank()) return name
            }
        }
    return "вложение"
}

private fun encodeUriToBase64(context: Context, uri: Uri): String? {
    return try {
        val original = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: return null
        val maxSide = 1280.0
        val wScale = maxSide / original.width.toDouble()
        val hScale = maxSide / original.height.toDouble()
        val ratio = minOf(minOf(wScale, hScale), 1.0)
        val newW = (original.width * ratio).toInt().coerceAtLeast(1)
        val newH = (original.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(original, newW, newH, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}

private fun readTextFromUri(context: Context, uri: Uri): String? {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val limit = if (bytes.size < 24_000) bytes.size else 24_000
        String(bytes.copyOf(limit), StandardCharsets.UTF_8)
    } catch (_: Exception) {
        null
    }
}
