package com.ares.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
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

@Composable
fun AresCoreLogo(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "ares_rings")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 2600 else 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 1800 else 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner"
    )

    Canvas(modifier = Modifier.size(168.dp)) {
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

        drawCircle(color = cyan.copy(alpha = 0.18f), radius = 34.dp.toPx(), center = center)
        drawCircle(color = cyan, radius = 14.dp.toPx(), center = center)
    }
}
@Composable
fun AresScreen() {
    val context = LocalContext.current
    val alerts = remember { mutableStateListOf<AlertItem>() }
    var nextId by remember { mutableIntStateOf(1) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var timerMinutes by remember { mutableStateOf("5") }
    var reminderText by remember { mutableStateOf("") }
    var reminderMinutes by remember { mutableStateOf("15") }
    var recipient by remember { mutableStateOf("") }
    var messageText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Система готова") }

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
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "АРЕС",
            color = Color(0xFF22D3EE),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 4.sp
        )

        AresCoreLogo(active = alerts.any { it.triggerAtMillis > nowMillis })

        Text(text = status, color = Color(0xFF94A3B8), fontSize = 13.sp)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Таймеры и напоминания", color = Color.White, fontWeight = FontWeight.SemiBold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = timerMinutes,
                        onValueChange = { timerMinutes = it.filter(Char::isDigit) },
                        label = { Text("Минуты") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val mins = timerMinutes.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                            val target = System.currentTimeMillis() + mins * 60_000L
                            val id = nextId++
                            val label = "Таймер на $mins мин"
                            alerts.add(0, AlertItem(id, label, "Таймер", target))
                            SystemActions.scheduleAlert(context, id, target, "Арес · Таймер", label)
                            status = "Запущен: $label"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0891B2))
                    ) {
                        Text("Старт")
                    }
                }

                OutlinedTextField(
                    value = reminderText,
                    onValueChange = { reminderText = it },
                    label = { Text("Текст напоминания") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = reminderMinutes,
                        onValueChange = { reminderMinutes = it.filter(Char::isDigit) },
                        label = { Text("Через (мин)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val mins = reminderMinutes.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                            val text = reminderText.trim().ifEmpty { "Напоминание" }
                            val target = System.currentTimeMillis() + mins * 60_000L
                            val id = nextId++
                            alerts.add(0, AlertItem(id, text, "Напоминание", target))
                            SystemActions.scheduleAlert(context, id, target, "Арес · Напоминание", text)
                            reminderText = ""
                            status = "Добавлено напоминание через $mins мин"
                        }
                    ) {
                        Text("Напомнить")
                    }
                }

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

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Отправка текста", color = Color.White, fontWeight = FontWeight.SemiBold)

                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Кому") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    label = { Text("Сообщение") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (messageText.isNotBlank()) {
                                SystemActions.shareText(context, recipient.trim(), messageText.trim())
                                status = "Открыто меню отправки"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0891B2))
                    ) {
                        Text("Поделиться")
                    }
                    OutlinedButton(
                        onClick = {
                            if (messageText.isNotBlank()) {
                                SystemActions.sendToMacroDroid(context, recipient.trim(), messageText.trim())
                                status = "Передано в MacroDroid"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("В MacroDroid")
                    }
                }
            }
        }
    }
}
