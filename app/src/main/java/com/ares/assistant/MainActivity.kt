package com.ares.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

data class AlertItem(
    val id: Int,
    val label: String,
    val kind: String,
    val triggerAtMillis: Long
)

class MainActivity : ComponentActivity() {
    private val requestPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (needed.isNotEmpty()) {
            requestPermissions.launch(needed.toTypedArray())
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF22D3EE),
                    background = Color(0xFF070B14),
                    surface = Color(0xFF0F172A)
                )
            ) {
                AresScreen()
            }
        }
    }
}

private fun parseDurationMillis(text: String): Pair<Long, String>? {
    val regex = Regex("""(\d+)\s*(секунд\p{L}*|сек|минут\p{L}*|мин|час\p{L}*)""")
    val match = regex.find(text.lowercase()) ?: return null
    val amount = match.groupValues[1].toLongOrNull()?.coerceAtLeast(1L) ?: return null
    val unit = match.groupValues[2]
    val multiplier = when {
        unit.startsWith("сек") -> 1_000L
        unit.startsWith("час") -> 3_600_000L
        else -> 60_000L
    }
    return (amount * multiplier) to match.value
}
@Composable
fun AresCoreLogo(active: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "ares_rings")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 2400 else 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 1600 else 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner"
    )

    Box(
        modifier = Modifier
            .size(188.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(188.dp)) {
            val cyan = Color(0xFF22D3EE)
            val blue = Color(0xFF3B82F6)
            val center = Offset(size.width / 2f, size.height / 2f)

            val outerInset = 10.dp.toPx()
            val outerSize = Size(size.width - outerInset * 2, size.height - outerInset * 2)
            drawArc(
                color = cyan,
                startAngle = outerAngle,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(outerInset, outerInset),
                size = outerSize,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = cyan.copy(alpha = 0.45f),
                startAngle = outerAngle + 180f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(outerInset, outerInset),
                size = outerSize,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )

            val innerInset = 28.dp.toPx()
            val innerSize = Size(size.width - innerInset * 2, size.height - innerInset * 2)
            drawArc(
                color = blue,
                startAngle = innerAngle,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = innerSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = cyan.copy(alpha = 0.7f),
                startAngle = innerAngle + 200f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = innerSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            drawCircle(color = cyan.copy(alpha = 0.18f), radius = 38.dp.toPx(), center = center)
            drawCircle(color = cyan, radius = 16.dp.toPx(), center = center)
        }
    }
}

@Composable
fun AresScreen() {
    val context = LocalContext.current
    val alerts = remember { mutableStateListOf<AlertItem>() }
    var nextId by remember { mutableIntStateOf(1) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastHeard by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Нажми на логотип и скажи команду") }

    fun handleVoiceCommand(rawText: String) {
        val cleaned = rawText.trim()
            .replace(Regex("""^(арес|арис|джарвис)[,.\s]+""", RegexOption.IGNORE_CASE), "")
            .trim()
        val lower = cleaned.lowercase()
        lastHeard = cleaned

        if (lower.contains("таймер")) {
            val parsed = parseDurationMillis(lower)
            val durationMs = parsed?.first ?: 300_000L
            val label = "Таймер (${parsed?.second ?: "5 минут"})"
            val target = System.currentTimeMillis() + durationMs
            val id = nextId++
            alerts.add(0, AlertItem(id, label, "Таймер", target))
            SystemActions.scheduleAlert(context, id, target, "Арес · Таймер", label)
            status = "Запустил: $label"
            return
        }

        if (lower.contains("напомн")) {
            val parsed = parseDurationMillis(lower)
            val durationMs = parsed?.first ?: 900_000L
            val body = cleaned
                .replace(Regex("""напомн\p{L}*""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""через\s+\d+\s*(секунд\p{L}*|сек|минут\p{L}*|мин|час\p{L}*)""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifEmpty { "Напоминание" }
            val target = System.currentTimeMillis() + durationMs
            val id = nextId++
            alerts.add(0, AlertItem(id, body, "Напоминание", target))
            SystemActions.scheduleAlert(context, id, target, "Арес · Напоминание", body)
            status = "Напомню через ${parsed?.second ?: "15 минут"}: $body"
            return
        }

        val msgMatch = Regex("""^(?:напиши|отправь)\s+(\S+)\s+(.+)$""", RegexOption.IGNORE_CASE).find(cleaned)
        if (msgMatch != null) {
            val recipient = msgMatch.groupValues[1]
            val body = msgMatch.groupValues[2]
            SystemActions.sendToMacroDroid(context, recipient, body)
            status = "Передал в MacroDroid для $recipient"
            return
        }

                status = "Думаю..."
        Thread {
            val reply = AresBrain.ask(cleaned)
            status = reply
        }.start()
    
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            handleVoiceCommand(spoken)
        } else {
            status = "Не расслышал, попробуй ещё раз"
        }
    }

    fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Слушаю команду для Ареса...")
        }
        runCatching {
            speechLauncher.launch(intent)
        }.onFailure {
            status = "На телефоне не найден голосовой ввод Google"
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B14))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "АРЕС",
            color = Color(0xFF22D3EE),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp
        )

        AresCoreLogo(
            active = alerts.any { it.triggerAtMillis > nowMillis },
            onClick = { startListening() }
        )

        Button(
            onClick = { startListening() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0891B2)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text("Сказать Аресу", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }

        Text(
            text = status,
            color = Color(0xFF94A3B8),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        if (lastHeard.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Text(
                    text = "Ты сказал: «$lastHeard»",
                    color = Color(0xFFE2E8F0),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        if (alerts.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Активные задачи", color = Color.White, fontWeight = FontWeight.SemiBold)
                    alerts.forEach { item ->
                        val leftSec = ((item.triggerAtMillis - nowMillis) / 1000L).coerceAtLeast(0L)
                        val mm = leftSec / 60L
                        val ss = leftSec % 60L
                        val timeLabel = if (leftSec > 0L) "%02d:%02d".format(mm, ss) else "Готово"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${item.kind}: ${item.label}", color = Color(0xFFE2E8F0), fontSize = 13.sp)
                            Text(timeLabel, color = Color(0xFF22D3EE), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
