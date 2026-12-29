package com.ares.assistant

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun AresSettingsDialog(
    onModeApplied: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var pitch by remember { mutableFloatStateOf(AresSettings.getPitch(context)) }
    var rate by remember { mutableFloatStateOf(AresSettings.getSpeechRate(context)) }
    var speakEnabled by remember { mutableStateOf(AresSettings.isSpeakEnabled(context)) }
    var muteBeep by remember { mutableStateOf(AresSettings.isMuteBeepEnabled(context)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E1826),
        title = {
            Text(
                text = "Настройки",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Озвучивать ответы", color = Color.White, fontSize = 14.sp)
                    Switch(
                        checked = speakEnabled,
                        onCheckedChange = {
                            speakEnabled = it
                            AresSettings.setSpeakEnabled(context, it)
                            if (!it) AresVoice.stop()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Глушить «цынь» микрофона", color = Color.White, fontSize = 14.sp)
                    Switch(
                        checked = muteBeep,
                        onCheckedChange = {
                            muteBeep = it
                            AresSettings.setMuteBeepEnabled(context, it)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Тон голоса: ${(pitch * 100).roundToInt()}%",
                    color = Color(0xFF8EA1B4),
                    fontSize = 12.sp
                )
                Slider(
                    value = pitch,
                    onValueChange = {
                        pitch = it
                        AresSettings.setPitch(context, it)
                        AresVoice.applySettings(context)
                    },
                    valueRange = 0.65f..1.25f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF16C2E8),
                        activeTrackColor = Color(0xFF16C2E8)
                    )
                )

                Text(
                    text = "Скорость речи: ${(rate * 100).roundToInt()}%",
                    color = Color(0xFF8EA1B4),
                    fontSize = 12.sp
                )
                Slider(
                    value = rate,
                    onValueChange = {
                        rate = it
                        AresSettings.setSpeechRate(context, it)
                        AresVoice.applySettings(context)
                    },
                    valueRange = 0.75f..1.35f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF16C2E8),
                        activeTrackColor = Color(0xFF16C2E8)
                    )
                )

                TextButton(
                    onClick = {
                        AresVoice.applySettings(context)
                        AresVoice.speak(context, "Системы в норме. Готов к работе.")
                    }
                ) {
                    Text(text = "Проверить голос", color = Color(0xFF16C2E8), fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Режимы громкости", color = Color(0xFF8EA1B4), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Дом" to AresMode.HOME,
                        "Школа" to AresMode.SCHOOL,
                        "Улица" to AresMode.STREET
                    ).forEach { (label, mode) ->
                        Button(
                            onClick = { onModeApplied(AresModeManager.applyMode(context, mode)) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF152233)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Text(text = label.toString(), color = Color.White, fontSize = 12.sp)

                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    TextButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {
                            }
                        }
                    ) {
                        Text(
                            text = "Доступ «Не беспокоить»",
                            color = Color(0xFF8EA1B4),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Готово", color = Color(0xFF16C2E8))
            }
        }
    )
}
