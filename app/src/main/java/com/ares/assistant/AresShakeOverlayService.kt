package com.ares.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.sqrt
import com.ares.assistant.R

class AresShakeOverlayService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var lastShakeMs = 0L

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val channelId = "ares_shake"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "АРЕС фон", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
            val notif = Notification.Builder(this, channelId)
                .setContentTitle("АРЕС наготове")
                .setContentText("Встряхни телефон для быстрого ответа")
                .setSmallIcon(R.mipmap.ic_launcher)
                .build()
            startForeground(101, notif)
        }

        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (gForce > 2.4f && now - lastShakeMs > 1500L) {
            lastShakeMs = now
            toggleOverlay()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun toggleOverlay() {
        if (overlayView != null) {
            hideOverlay()
            return
        }
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#EE0F172A"))
            cornerRadius = 40f
            setStroke(3, Color.parseColor("#38BDF8"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(36, 28, 36, 28)
        }
        val answerView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            text = "Экран считан. Выбери быстрое действие:"
        }
        box.addView(answerView)

        val quickActions = listOf(
            "Что на экране?" to "Коротко объясни, что сейчас на экране.",
            "Реши задачу" to "Реши задачу с экрана по шагам.",
            "Сделай выжимку" to "Дай 3 главных тезиса с экрана.",
            "Скрыть" to ""
        )
        quickActions.forEach { (label, prompt) ->
            val btn = Button(this).apply {
                text = label
                setOnClickListener {
                    if (prompt.isEmpty()) {
                        hideOverlay()
                    } else {
                        val screen = AresScreenService.getLiveScreenText()
                        answerView.text = if (screen.isBlank()) {
                            "Включи АРЕС в Спецвозможностях, чтобы видеть экран."
                        } else {
                            "Запрос: $prompt\nНайдено строк: ${screen.lines().size}"
                        }
                    }
                }
            }
            box.addView(btn)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            y = 120
        }
        overlayView = box
        windowManager.addView(box, params)
    }

    private fun hideOverlay() {
        overlayView?.let { windowManager.removeView(it) }
        overlayView = null
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        hideOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
