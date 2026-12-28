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
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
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

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun toggleOverlay() {
        if (overlayView != null) {
            hideOverlay()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 28)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6141824"))
                cornerRadius = 36f
                setStroke(2, Color.parseColor("#55FFFFFF"))
            }
        }

        val title = TextView(this).apply {
            text = "АРЕС на связи"
            setTextColor(Color.WHITE)
            textSize = 16f
        }

        val openAppBtn = Button(this).apply {
            text = "Открыть АРЕС"
            setOnClickListener {
                hideOverlay()
                packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launch)
                }
            }
        }

        val closeBtn = Button(this).apply {
            text = "Закрыть"
            setOnClickListener {
                AresCommandRunner.stopLoop()
                hideOverlay()
            }
        }

        container.addView(title)
        container.addView(openAppBtn)
        container.addView(closeBtn)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
        }

        overlayView = container
        runCatching {
            windowManager.addView(container, params)
        }.onFailure {
            overlayView = null
        }
    }

    private fun hideOverlay() {
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        overlayView = null
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        hideOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
