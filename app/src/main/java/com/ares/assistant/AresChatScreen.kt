package com.ares.assistant

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}.getOrNull()

private fun encodeResizedJpeg(context: Context, uri: Uri): String? {
    val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val scale = minOf(1f, 1280f / maxOf(src.width, src.height).coerceAtLeast(1))
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true) else src
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

private fun readFilePreview(context: Context, uri: Uri): String {
    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
        val buf = ByteArray(24_000)
        val n = stream.read(buf)
        if (n > 0) buf.copyOf(n) else ByteArray(0)
    } ?: return "Не удалось прочитать файл."
    if (bytes.take(512).count { it == 0.toByte() } > 2) {
        return "Бинарный файл (${bytes.size} байт). Base64:\n" + Base64.encodeToString(bytes.take(2048).toByteArray(), Base64.NO_WRAP)
    }
    val text = String(bytes, Charsets.UTF_8)
    return if (bytes.size >= 24_000) "$text\n...[обрезано до 24 КБ]" else text
}
@Composable
fun AresScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val alerts = remember { mutableStateListOf<AlertItem>() }
    val messages = remember { mutableStateListOf(ChatMessage(0, false, "На связи. Пиши, диктуй голосом или прикрепляй фото и файлы.")) }
    var nextAlertId by remember { mutableIntStateOf(1) }
    var nextMsgId by remember { mutableIntStateOf(1) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var status by remember { mutableStateOf("Нажми на логотип или напиши сообщение") }
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFileUri by remember { mutableStateOf<Uri?>(null) }
    var pendingName by remember { mutableStateOf<String?>(null) }

    fun addMsg(isUser: Boolean, text: String): Int = nextMsgId++.also { messages.add(ChatMessage(it, isUser, text)) }
    fun clearAttachment() { pendingImageUri = null; pendingFileUri = null; pendingName = null }

    fun submit(raw: String, img: Uri? = null, file: Uri? = null, name: String? = null) {
        val cleaned = raw.trim().replace(Regex("^(арес|арис|джарвис)[,.\\s]+", RegexOption.IGNORE_CASE), "").trim()
        if (cleaned.isEmpty() && img == null && file == null) return
        val preview = buildString {
            if (cleaned.isNotEmpty()) append(cleaned)
            if (!name.isNullOrBlank()) {
                if (isNotEmpty()) append("\n")
                append(if (img != null) "Фото: $name" else "Файл: $name")
            }
        }
        addMsg(true, preview)
        val lower = cleaned.lowercase()
        if (img == null && file == null) {
            if (lower.contains("таймер")) {
                val p = parseDurationMillis(lower)
                val label = "Таймер (${p?.second ?: "5 минут"})"
                val target = System.currentTimeMillis() + (p?.first ?: 300_000L)
                val id = nextAlertId++
                alerts.add(0, AlertItem(id, label, "Таймер", target))
                runCatching { SystemActions.scheduleAlert(context, id, target, "Арес · Таймер", label) }
                status = "Запустил: $label"; addMsg(false, status); return
            }
            if (lower.contains("напомн")) {
                val p = parseDurationMillis(lower)
                val body = cleaned.replace(Regex("напомн\\p{L}*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("через\\s+\\d+\\s*(секунд\\p{L}*|сек|минут\\p{L}*|мин|час\\p{L}*)", RegexOption.IGNORE_CASE), "")
                    .trim().ifEmpty { "Напоминание" }
                val target = System.currentTimeMillis() + (p?.first ?: 900_000L)
                val id = nextAlertId++
                alerts.add(0, AlertItem(id, body, "Напоминание", target))
                runCatching { SystemActions.scheduleAlert(context, id, target, "Арес · Напоминание", body) }
                status = "Напомню через ${p?.second ?: "15 минут"}: $body"; addMsg(false, status); return
            }
            val m = Regex("^(?:напиши|отправь)\\s+(\\S+)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
            if (m != null) {
                runCatching { SystemActions.sendToMacroDroid(context, m.groupValues[1], m.groupValues[2]) }
                status = "Передал в MacroDroid для ${m.groupValues[1]}"; addMsg(false, status); return
            }
        }
        val waitId = addMsg(false, "Думаю...")
        status = "Думаю..."; isSending = true
        scope.launch {
            val reply = withContext(Dispatchers.IO) {
                try {
                    AresBrain.ask(cleaned, img?.let { encodeResizedJpeg(context, it) }, if (file != null) name else null, file?.let { readFilePreview(context, it) })
                } catch (t: Throwable) {
                    "Ошибка (${t.javaClass.simpleName}): ${t.message ?: "без описания"}"
                }
            }
            val idx = messages.indexOfFirst { it.id == waitId }
            if (idx >= 0) messages[idx] = messages[idx].copy(text = reply)
            status = "Готово"; isSending = false
        }
    }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) submit(spoken) else status = "Не расслышал, попробуй ещё раз"
    }
    val pickImg = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { pendingImageUri = uri; pendingFileUri = null; pendingName = queryDisplayName(context, uri) ?: "photo.jpg" }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pendingFileUri = uri; pendingImageUri = null; pendingName = queryDisplayName(context, uri) ?: "document" }
    }
    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Слушаю команду для Ареса...")
        }
        runCatching { speech.launch(intent) }.onFailure { status = "Не найден голосовой ввод Google" }
    }

    LaunchedEffect(Unit) { while (true) { nowMillis = System.currentTimeMillis(); delay(1000L) } }
    LaunchedEffect(messages.size, messages.lastOrNull()?.text) { scrollState.animateScrollTo(scrollState.maxValue) }

    Column(Modifier.fillMaxSize().background(Color(0xFF070B14)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("АРЕС", color = Color(0xFF22D3EE), fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
            AresCoreLogo(active = isSending || alerts.any { it.triggerAtMillis > nowMillis }, onClick = { listen() })
            TextButton(onClick = { AresBrain.clearHistory(); messages.clear(); addMsg(false, "История очищена."); status = "История очищена" }) {
                Text("Очистить", color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
        }
        Text(status, color = Color(0xFF94A3B8), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (alerts.isNotEmpty()) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(Color(0xFF0F172A))) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    alerts.forEach { item ->
                        val left = ((item.triggerAtMillis - nowMillis) / 1000L).coerceAtLeast(0L)
                        val t = if (left > 0L) "%02d:%02d".format(left / 60L, left % 60L) else "Готово"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.kind}: ${item.label}", color = Color(0xFFE2E8F0), fontSize = 12.sp)
                            Text(t, color = Color(0xFF22D3EE), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            messages.forEach { msg ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start) {
                    Card(Modifier.widthIn(max = 300.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(if (msg.isUser) Color(0xFF0891B2) else Color(0xFF0F172A))) {
                        Text(msg.text, color = Color(0xFFF8FAFC), fontSize = 14.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
        if (!pendingName.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth().clickable { clearAttachment() }, shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(Color(0xFF0F172A))) {
                Text("Прикреплено: $pendingName (нажми, чтобы убрать)", color = Color(0xFF22D3EE), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button({ pickImg.launch("image/*") }, Modifier.weight(1f), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(Color(0xFF0F172A))) { Text("Фото", color = Color(0xFF22D3EE), fontSize = 13.sp) }
            Button({ pickFile.launch(arrayOf("*/*")) }, Modifier.weight(1f), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(Color(0xFF0F172A))) { Text("Файл", color = Color(0xFF22D3EE), fontSize = 13.sp) }
            Button({ listen() }, Modifier.weight(1f), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(Color(0xFF0891B2))) { Text("Голос", color = Color.White, fontSize = 13.sp) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(inputText, { inputText = it }, Modifier.weight(1f), placeholder = { Text("Напиши Аресу...", color = Color(0xFF64748B), fontSize = 14.sp) }, maxLines = 3, shape = RoundedCornerShape(18.dp))
            Spacer(Modifier.width(8.dp))
            Button({ val t = inputText; val i = pendingImageUri; val f = pendingFileUri; val n = pendingName; inputText = ""; clearAttachment(); submit(t, i, f, n) }, enabled = !isSending, shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(Color(0xFF0891B2))) {
                Text("→", color = Color.White, fontSize = 18.sp)
            }
        }
    }
}
