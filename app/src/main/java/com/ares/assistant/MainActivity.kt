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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

data class AlertItem(
    val id: Int,
    val label: String,
    val kind: String,
    val triggerAtMillis: Long
)

data class ChatMessage(
    val id: Int,
    val isUser: Boolean,
    val text: String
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

fun parseDurationMillis(text: String): Pair<Long, String>? {
    val regex = Regex("(\\d+)\\s*(секунд\\p{L}*|сек|минут\\p{L}*|мин|час\\p{L}*)")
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
            .size(116.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(116.dp)) {
            val cyan = Color(0xFF22D3EE)
            val blue = Color(0xFF3B82F6)
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerInset = 6.dp.toPx()
            val outerSize = Size(size.width - outerInset * 2, size.height - outerInset * 2)
            drawArc(cyan, outerAngle, 110f, false, Offset(outerInset, outerInset), outerSize, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
            drawArc(cyan.copy(alpha = 0.45f), outerAngle + 180f, 110f, false, Offset(outerInset, outerInset), outerSize, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
            val innerInset = 18.dp.toPx()
            val innerSize = Size(size.width - innerInset * 2, size.height - innerInset * 2)
            drawArc(blue, innerAngle, 140f, false, Offset(innerInset, innerInset), innerSize, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            drawArc(cyan.copy(alpha = 0.7f), innerAngle + 200f, 90f, false, Offset(innerInset, innerInset), innerSize, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(cyan.copy(alpha = 0.18f), 24.dp.toPx(), center)
            drawCircle(cyan, 10.dp.toPx(), center)
        }
    }
}
