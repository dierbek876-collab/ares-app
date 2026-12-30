package com.ares.assistant

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun AresSettingsDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedMode by remember { mutableStateOf(AresModeManager.getMode(context)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Настройки АРЕСа") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = "Режим ответа")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modes = listOf(
                        "Быстрый" to AresMode.FAST,
                        "Умный" to AresMode.SMART,
                        "Творческий" to AresMode.CREATIVE
                    )

                    for ((label, mode) in modes) {
                        val isSelected = selectedMode == mode
                        TextButton(
                            onClick = {
                                selectedMode = mode
                                AresModeManager.setMode(context, mode)
                                onSaved()
                            }
                        ) {
                            Text(text = if (isSelected) "✓ $label" else label)
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    TextButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            } catch (_: Exception) {
                            }
                        }
                    ) {
                        Text(text = "Поверх других окон")
                    }
                }

                TextButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            )
                        } catch (_: Exception) {
                        }
                    }
                ) {
                    Text(text = "Спец. возможности")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Готово")
            }
        }
    )
}
