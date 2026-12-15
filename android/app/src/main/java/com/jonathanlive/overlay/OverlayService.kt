package com.jonathanlive.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView

class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private val views = mutableListOf<View>()

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val prefs = getSharedPreferences("overlay_settings", MODE_PRIVATE)
        val color = prefs.getInt("color", 0xDD6545D8.toInt())
        val top = prefs.getString("top_text", "🔥 JONATHAN LIVE · FREE FIRE") ?: "JONATHAN LIVE"
        val bottom = prefs.getString("bottom_text", "SEGUIME PARA MÁS PARTIDAS 💜") ?: "SEGUIME"
        val imageUri = prefs.getString("bottom_image_uri", null)

        addTextBanner(top, Gravity.TOP, color)
        if (!imageUri.isNullOrBlank()) addImageBanner(imageUri, color)
        else addTextBanner(bottom, Gravity.BOTTOM, color)
    }

    private fun startAsForeground() {
        val channelId = "jonathan_live_overlay"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Banners flotantes", NotificationManager.IMPORTANCE_LOW))
        }
        val notification: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("JONATHAN LIVE está activo")
                .setContentText("Tus banners flotantes están en pantalla")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("JONATHAN LIVE está activo")
                .setContentText("Tus banners flotantes están en pantalla")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
        }
        startForeground(7, notification)
    }

    private fun addTextBanner(label: String, verticalGravity: Int, color: Int) {
        val banner = TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(color)
            gravity = Gravity.CENTER
            setPadding(14, 14, 14, 14)
            elevation = 12f
        }
        addOverlayView(banner, verticalGravity, WindowManager.LayoutParams.WRAP_CONTENT)
    }

    private fun addImageBanner(uriString: String, color: Int) {
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(color)
            setImageURI(Uri.parse(uriString))
            elevation = 12f
            contentDescription = "Imagen del banner inferior"
        }
        val height = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 112f, resources.displayMetrics
        ).toInt()
        addOverlayView(image, Gravity.BOTTOM, height)
    }

    private fun addOverlayView(view: View, verticalGravity: Int, height: Int) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = verticalGravity or Gravity.CENTER_HORIZONTAL
        }
        windowManager.addView(view, params)
        views.add(view)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        views.forEach { view -> runCatching { windowManager.removeView(view) } }
        views.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
