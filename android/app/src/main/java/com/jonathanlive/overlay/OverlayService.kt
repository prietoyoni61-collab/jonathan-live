package com.jonathanlive.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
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
        val top = prefs.getString("top_text", "JONATHAN LIVE · FREE FIRE") ?: "JONATHAN LIVE"
        val bottom = prefs.getString("bottom_text", "SEGUIME PARA MÁS PARTIDAS 💜") ?: "SEGUIME"
        val imageUri = prefs.getString("bottom_image_uri", null)

        addTextBanner("🔴 LIVE  •  $top", Gravity.TOP, color, 58)
        if (!imageUri.isNullOrBlank()) addImageBanner(imageUri, bottom, color)
        else addTextBanner(bottom, Gravity.BOTTOM, color, 64)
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
                .setContentText("Overlay gamer activo sobre tus aplicaciones")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("JONATHAN LIVE está activo")
                .setContentText("Overlay gamer activo sobre tus aplicaciones")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
        }
        startForeground(7, notification)
    }

    private fun gamerBackground(color: Int, radius: Float = 16f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(0xF012102B.toInt())
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(2f), color or 0xFF000000.toInt())
        }
    }

    private fun addTextBanner(label: String, verticalGravity: Int, color: Int, heightDp: Int) {
        val banner = TextView(this).apply {
            text = label
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = gamerBackground(color)
            gravity = Gravity.CENTER
            setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
            setShadowLayer(8f, 0f, 0f, color)
            elevation = dp(10f).toFloat()
            maxLines = 2
        }
        addOverlayView(banner, verticalGravity, dp(heightDp.toFloat()))
    }

    private fun addImageBanner(uriString: String, caption: String, color: Int) {
        val frame = FrameLayout(this).apply {
            background = gamerBackground(color, 18f)
            clipToOutline = true
            elevation = dp(10f).toFloat()
        }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageURI(Uri.parse(uriString))
            contentDescription = "Imagen del banner inferior"
        }
        frame.addView(image, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        if (caption.isNotBlank()) {
            val label = TextView(this).apply {
                text = caption
                textSize = 12f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setBackgroundColor(0xB8000000.toInt())
                gravity = Gravity.CENTER
                setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
                maxLines = 1
            }
            frame.addView(label, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ))
        }
        addOverlayView(frame, Gravity.BOTTOM, dp(126f))
    }

    private fun addOverlayView(view: View, verticalGravity: Int, height: Int) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = verticalGravity or Gravity.CENTER_HORIZONTAL
            if (verticalGravity == Gravity.TOP) y = dp(28f)
            else y = dp(24f)
        }
        windowManager.addView(view, params)
        views.add(view)
    }

    private fun dp(value: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics
    ).toInt()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        views.forEach { view -> runCatching { windowManager.removeView(view) } }
        views.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
