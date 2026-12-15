package com.jonathanlive.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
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

        val (screenW, screenH) = screenSize()
        for (i in 1..3) {
            val uri = prefs.getString("image_uri_$i", null) ?: continue
            val wPct = prefs.getInt("img_${i}_w", 35).coerceIn(5, 100)
            val hPct = prefs.getInt("img_${i}_h", 18).coerceIn(5, 60)
            val xPct = prefs.getInt("img_${i}_x", 5).coerceIn(0, 100 - wPct)
            val yPct = prefs.getInt("img_${i}_y", 15 + (i - 1) * 12).coerceIn(0, 100 - hPct)
            val imageWidth = (screenW * wPct / 100).coerceAtLeast(dp(40f))
            val imageHeight = (screenH * hPct / 100).coerceAtLeast(dp(40f))
            val maxX = (screenW - imageWidth).coerceAtLeast(0)
            val maxY = (screenH - imageHeight).coerceAtLeast(0)
            val image = addFloatingImage(i, uri, imageWidth, imageHeight,
                maxX * xPct / 100, maxY * yPct / 100)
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

    private fun pointerDistance(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx: Float
        val dy: Float
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            dx = event.getRawX(0) - event.getRawX(1)
            dy = event.getRawY(0) - event.getRawY(1)
        } else {
            dx = event.getX(0) - event.getX(1)
            dy = event.getY(0) - event.getY(1)
        }
        return kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }

    private fun addFloatingImage(slot: Int, uriString: String, width: Int, height: Int, x: Int, y: Int): ImageView {
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageURI(Uri.parse(uriString))
            contentDescription = "Imagen flotante personalizable"
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            elevation = 0f
        }
        val safeWidth = width.coerceAtLeast(dp(40f))
        val safeHeight = height.coerceAtLeast(dp(40f))
        val params = touchableOverlayParams(safeWidth, safeHeight).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            val (screenWidth, screenHeight) = screenSize()
            this.x = x.coerceIn(0, (screenWidth - safeWidth).coerceAtLeast(0))
            this.y = y.coerceIn(0, (screenHeight - safeHeight).coerceAtLeast(0))
        }
        var pinchStartDistance = 0f
        var pinchStartWidth = safeWidth
        var pinchStartHeight = safeHeight
        var dragOffsetX = 0f
        var dragOffsetY = 0f
        image.setOnTouchListener { view, event ->
            val layout = view.layoutParams as WindowManager.LayoutParams
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragOffsetX = event.rawX - layout.x
                    dragOffsetY = event.rawY - layout.y
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount >= 2) {
                        pinchStartDistance = pointerDistance(event).coerceAtLeast(1f)
                        pinchStartWidth = layout.width
                        pinchStartHeight = layout.height
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount >= 2 && pinchStartDistance > 0f) {
                        val distance = pointerDistance(event)
                        val factor = (distance / pinchStartDistance).coerceIn(0.25f, 4f)
                        val (screenWidth, screenHeight) = screenSize()
                        val newWidth = (pinchStartWidth * factor).toInt().coerceIn(dp(40f), screenWidth)
                        val newHeight = (pinchStartHeight * factor).toInt().coerceIn(dp(40f), screenHeight)
                        layout.width = newWidth
                        layout.height = newHeight
                        layout.x = layout.x.coerceIn(0, (screenWidth - newWidth).coerceAtLeast(0))
                        layout.y = layout.y.coerceIn(0, (screenHeight - newHeight).coerceAtLeast(0))
                        view.requestLayout()
                    } else if (event.pointerCount == 1) {
                        val (screenWidth, screenHeight) = screenSize()
                        layout.x = (event.rawX - dragOffsetX).toInt().coerceIn(0, (screenWidth - layout.width).coerceAtLeast(0))
                        layout.y = (event.rawY - dragOffsetY).toInt().coerceIn(0, (screenHeight - layout.height).coerceAtLeast(0))
                    }
                    runCatching { windowManager.updateViewLayout(view, layout) }
                    true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    pinchStartDistance = 0f
                    true
                }
                MotionEvent.ACTION_UP -> {
                    pinchStartDistance = 0f
                    val (screenWidth, screenHeight) = screenSize()
                    val maxX = (screenWidth - layout.width).coerceAtLeast(1)
                    val maxY = (screenHeight - layout.height).coerceAtLeast(1)
                    getSharedPreferences("overlay_settings", MODE_PRIVATE).edit()
                        .putInt("img_${slot}_x", (layout.x * 100 / maxX).coerceIn(0, 100))
                        .putInt("img_${slot}_y", (layout.y * 100 / maxY).coerceIn(0, 100))
                        .putInt("img_${slot}_w", (layout.width * 100 / screenWidth).coerceIn(5, 100))
                        .putInt("img_${slot}_h", (layout.height * 100 / screenHeight).coerceIn(5, 60))
                        .apply()
                    true
                }
                MotionEvent.ACTION_CANCEL -> { pinchStartDistance = 0f; true }
                else -> true
            }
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

    private fun touchableOverlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    )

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

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        val point = Point()
        windowManager.defaultDisplay.getRealSize(point)
        return point.x.coerceAtLeast(1) to point.y.coerceAtLeast(1)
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
