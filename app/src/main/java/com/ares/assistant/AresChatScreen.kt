package com.ares.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class AresWakeListener(
    private val context: Context,
    private val onStateChanged: (isDictating: Boolean, draftText: String) -> Unit,
    private val onCommandReady: (finalText: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var recognizer: SpeechRecognizer? = null
    private var dictating = false
    private var beepMuted = false
    private val buffer = StringBuilder()

    private val stopRegex = Regex(
        "[\\s,.:;!?]*хорошо[.!?\\s]*$",
        RegexOption.IGNORE_CASE
    )

    fun start() {}

    fun beginDictationNow() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        dictating = true
        buffer.clear()
        onStateChanged(true, "")
        mainHandler.post {
            ensureRecognizer()
            listenOnce()
        }
    }

    fun stop() {
        dictating = false
        buffer.clear()
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
            setBeepMuted(false)
        }
        onStateChanged(false, "")
    }

    private fun setBeepMuted(mute: Boolean) {
        if (mute && !AresSettings.isMuteBeepEnabled(context)) return
        val am = audioManager ?: return
        if (beepMuted == mute) return
        beepMuted = mute
        val direction = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, direction, 0)
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, direction, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun ensureRecognizer() {
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(listener)
            }
        }
    }

    private fun listenOnce() {
        if (!dictating) return
        setBeepMuted(true)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            setBeepMuted(false)
            dictating = false
            onStateChanged(false, "")
        }
    }

    private fun processChunk(raw: String, isFinal: Boolean) {
        if (!dictating) return
        val chunk = raw.trim()
        if (chunk.isEmpty()) return

        val hasStopWord = stopRegex.containsMatchIn(chunk)
        val cleaned = chunk.replace(stopRegex, "").trim()

        val combined = buildString {
            if (buffer.isNotEmpty()) append(buffer.toString().trim())
            if (cleaned.isNotEmpty()) {
                if (isNotEmpty()) append(' ')
                append(cleaned)
            }
        }.trim()

        if (hasStopWord || isFinal) {
            dictating = false
            buffer.clear()
            mainHandler.postDelayed({ setBeepMuted(false) }, 250L)
            onStateChanged(false, "")
            if (combined.isNotEmpty()) {
                onCommandReady(combined)
            }
            return
        }

        onStateChanged(true, combined)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            mainHandler.postDelayed({ setBeepMuted(false) }, 200L)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            setBeepMuted(true)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            processChunk(text, isFinal = false)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            processChunk(text, isFinal = true)
            mainHandler.postDelayed({ setBeepMuted(false) }, 250L)
        }

        override fun onError(error: Int) {
            val leftover = buffer.toString().trim()
            dictating = false
            buffer.clear()
            mainHandler.postDelayed({ setBeepMuted(false) }, 250L)
            onStateChanged(false, "")
            if (leftover.isNotEmpty()) {
                onCommandReady(leftover)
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
            sessions = AresChatHistoryStore.upsertSession(context, currentSessionId, messages)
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
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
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

            Row(modifier = Modifier.align(Alignment.CenterEnd)) {
                TextButton(
                    onClick = {
                        sessions = AresChatHistoryStore.loadSessions(context)
                        showHistory = true
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(text = "История", color = AccentCyan, fontSize = 12.sp)
                }
                TextButton(
                    onClick = { showSettings = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(text = "Опции", color = TextMuted, fontSize = 12.sp)
                }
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

    if (showHistory) {
        AresHistoryDialog(
            sessions = sessions,
            currentSessionId = currentSessionId,
            onNewChat = {
                AresVoice.stop()
                currentSessionId = UUID.randomUUID().toString()
                messages.clear()
                messages.add(AresMessage(fromUser = false, text = "Новый чат открыт. Слушаю."))
                AresBrain.clearHistory()
                showHistory = false
            },
            onSelect = { selected ->
                AresVoice.stop()
                currentSessionId = selected.id
                messages.clear()
                messages.addAll(selected.messages)
                AresBrain.loadHistory(selected.messages)
                showHistory = false
            },
            onDelete = { target ->
                sessions = AresChatHistoryStore.deleteSession(context, target.id)
                if (target.id == currentSessionId) {
                    currentSessionId = UUID.randomUUID().toString()
                    messages.clear()
                    AresBrain.clearHistory()
                }
            },
            onDismiss = { showHistory = false }
        )
    }

    if (showSettings) {
        AresSettingsDialog(
            onModeApplied = { statusText ->
                messages.add(AresMessage(fromUser = false, text = statusText))
            },
            onDismiss = { showSettings = false }
        )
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
            .size(116.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.size(116.dp)) {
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
