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
import android.os.Handler
import android.os.Looper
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
    private val scheduler = Handler(Looper.getMainLooper())
    private var activeStyle: Int = 0

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val prefs = getSharedPreferences("overlay_settings", MODE_PRIVATE)
        val color = prefs.getInt("color", 0xDD6545D8.toInt()) or 0xFF000000.toInt()
        activeStyle = prefs.getInt("overlay_style", 0).coerceIn(0, 3)
        val top = prefs.getString("top_text", "") ?: ""
        val bottom = prefs.getString("bottom_text", "") ?: ""
        if (top.isNotBlank()) addTextBanner("🔴 LIVE  •  $top", Gravity.TOP, color, 58)
        if (bottom.isNotBlank()) addTextBanner(bottom, Gravity.BOTTOM, color, 64)

        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        // Full-screen gamer frame: MATCH_PARENT lets Android resize it automatically on rotation.
        addView(GamerFrameView(), overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        ).apply { gravity = Gravity.TOP or Gravity.LEFT })
        for (i in 1..3) {
            val uri = prefs.getString("image_uri_$i", null) ?: continue
            val wPct = prefs.getInt("img_${i}_w", 35).coerceIn(5, 100)
            val hPct = prefs.getInt("img_${i}_h", 18).coerceIn(5, 60)
            val xPct = prefs.getInt("img_${i}_x", 5).coerceIn(0, 100 - wPct)
            val yPct = prefs.getInt("img_${i}_y", 15 + (i - 1) * 12).coerceIn(0, 100 - hPct)
            val image = addFloatingImage(uri, screenW * wPct / 100, screenH * hPct / 100,
                screenW * xPct / 100, screenH * yPct / 100)
            if (prefs.getBoolean("img_${i}_schedule", false)) {
                val showMs = prefs.getInt("img_${i}_show_min", 1).coerceIn(1, 60) * 60_000L
                val hideMs = prefs.getInt("img_${i}_hide_min", 1).coerceIn(1, 60) * 60_000L
                scheduleImage(image, showMs, hideMs)
            }
        }
    }

    private fun startAsForeground() {
        val channelId = "jonathan_live_overlay"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Banners flotantes", NotificationManager.IMPORTANCE_LOW))
        }
        val notification: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId).setContentTitle("JONATHAN LIVE está activo")
                .setContentText("Tus banners e imágenes están activos")
                .setSmallIcon(android.R.drawable.ic_menu_view).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("JONATHAN LIVE está activo")
                .setContentText("Tus banners e imágenes están activos")
                .setSmallIcon(android.R.drawable.ic_menu_view).build()
        }
        startForeground(7, notification)
    }

    private fun styleAccent(): Int = when (activeStyle) {
        1 -> 0xFF00D9FF.toInt()
        2 -> 0xFFFF3F9B.toInt()
        3 -> 0xFF9B7CFF.toInt()
        else -> 0xFF8D65FF.toInt()
    }

    private fun gamerBackground(color: Int, radius: Float = 16f) = GradientDrawable().apply {
        val accent = styleAccent()
        val dark = when (activeStyle) {
            1 -> 0xFF062430.toInt()
            2 -> 0xFF261024.toInt()
            3 -> 0xFF1A1238.toInt()
            else -> 0xFF12102B.toInt()
        }
        orientation = GradientDrawable.Orientation.TL_BR
        colors = intArrayOf(dark, 0xFF1B1740.toInt())
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(if (activeStyle == 3) 1.5f else 2f), accent)
    }

    private inner class GamerFrameView : View(this@OverlayService) {
        private val line = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val inset = dp(7f).toFloat()
            val corner = dp(34f).toFloat()
            val accent = styleAccent()
            // A crisp double neon border with open corners keeps the game visible.
            line.color = accent
            line.strokeWidth = dp(2.4f).toFloat()
            line.alpha = 245
            line.setShadowLayer(dp(7f).toFloat(), 0f, 0f, accent)
            val right = width - inset
            val bottom = height - inset
            canvas.drawLine(inset, inset, inset + corner, inset, line)
            canvas.drawLine(inset, inset, inset, inset + corner, line)
            canvas.drawLine(right - corner, inset, right, inset, line)
            canvas.drawLine(right, inset, right, inset + corner, line)
            canvas.drawLine(inset, bottom - corner, inset, bottom, line)
            canvas.drawLine(inset, bottom, inset + corner, bottom, line)
            canvas.drawLine(right - corner, bottom, right, bottom, line)
            canvas.drawLine(right, bottom - corner, right, bottom, line)
            line.clearShadowLayer()
            line.strokeWidth = dp(1f).toFloat()
            line.alpha = 120
            val inner = dp(12f).toFloat()
            canvas.drawRoundRect(inset + inner, inset + inner, right - inner, bottom - inner,
                dp(12f).toFloat(), dp(12f).toFloat(), line)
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
        val params = overlayParams(WindowManager.LayoutParams.MATCH_PARENT, dp(heightDp.toFloat())).apply {
            gravity = verticalGravity or Gravity.CENTER_HORIZONTAL
            y = if (verticalGravity == Gravity.TOP) dp(28f) else dp(24f)
        }
        addView(banner, params)
    }

    private fun addFloatingImage(uriString: String, width: Int, height: Int, x: Int, y: Int): ImageView {
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageURI(Uri.parse(uriString))
            contentDescription = "Imagen flotante personalizable"
            background = gamerBackground(styleAccent(), 12f)
            setPadding(dp(2f), dp(2f), dp(2f), dp(2f))
            elevation = dp(12f).toFloat()
        }
        val params = overlayParams(width.coerceAtLeast(dp(40f)), height.coerceAtLeast(dp(40f))).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x.coerceAtMost(resources.displayMetrics.widthPixels - dp(40f))
            this.y = y.coerceAtMost(resources.displayMetrics.heightPixels - dp(40f))
        }
        addView(image, params)
        return image
    }

    private fun scheduleImage(image: ImageView, showMs: Long, hideMs: Long) {
        val cycle = object : Runnable {
            private var showing = true
            override fun run() {
                showing = !showing
                image.visibility = if (showing) View.VISIBLE else View.INVISIBLE
                scheduler.postDelayed(this, if (showing) showMs else hideMs)
            }
        }
        scheduler.postDelayed(cycle, showMs)
    }

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    )

    private fun addView(view: View, params: WindowManager.LayoutParams) {
        windowManager.addView(view, params)
        views.add(view)
    }

    private fun dp(value: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onDestroy() {
        scheduler.removeCallbacksAndMessages(null)
        views.forEach { view -> runCatching { windowManager.removeView(view) } }
        views.clear()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
