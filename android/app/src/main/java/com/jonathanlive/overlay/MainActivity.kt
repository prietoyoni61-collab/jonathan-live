package com.jonathanlive.overlay

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.hypot

class MainActivity : Activity() {
    private lateinit var topText: EditText
    private lateinit var bottomText: EditText
    private lateinit var preview: TouchPreview
    private var bannerColor: Int = 0xDD6545D8.toInt()
    private var overlayStyle: Int = 0
    private val imageUris = arrayOfNulls<String>(3)
    private val labels = arrayOfNulls<TextView>(3)
    private val seekBars = Array(3) { mutableMapOf<String, SeekBar>() }
    private val scheduleChecks = arrayOfNulls<CheckBox>(3)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("overlay_settings", MODE_PRIVATE)
        bannerColor = prefs.getInt("color", bannerColor)
        overlayStyle = prefs.getInt("overlay_style", 0)
        for (i in 0..2) imageUris[i] = prefs.getString("image_uri_${i + 1}", null)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 24, 20, 28)
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF090B20.toInt(), 0xFF171044.toInt(), 0xFF071C31.toInt()))
        }
        content.addView(TextView(this).apply {
            text = "JONATHAN LIVE"
            textSize = 28f
            setTextColor(0xFF9C85FF.toInt())
        })
        content.addView(TextView(this).apply {
            text = "TU PERFIL GAMER  ·  OVERLAYS PERSONALIZABLES"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 8)
        })
        content.addView(TextView(this).apply {
            text = "Elegí un estilo, agregá tus imágenes y armá tu pantalla a tu manera."
            textSize = 13f
            setTextColor(0xFFD1CBE8.toInt())
            setPadding(0, 0, 0, 10)
        })

        val profileCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF24205A.toInt(), 0xFF0D3448.toInt())
            ).apply { cornerRadius = dp(18).toFloat(); setStroke(dp(1), 0xFF5E8BFF.toInt()) }
        }
        profileCard.addView(TextView(this).apply {
            text = "PERFIL ACTIVO"
            textSize = 11f
            setTextColor(0xFF6EE7FF.toInt())
        })
        profileCard.addView(TextView(this).apply {
            text = "JONATHAN LIVE"
            textSize = 21f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        profileCard.addView(TextView(this).apply {
            text = "CREADOR  ·  FREE FIRE  ·  STREAM OVERLAYS"
            textSize = 10f
            setTextColor(0xFFD6D7FF.toInt())
        })
        content.addView(profileCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10); bottomMargin = dp(12)
        })

        preview = TouchPreview()
        content.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)))

        topText = EditText(this).apply {
            hint = "Texto del banner superior"
            setText(prefs.getString("top_text", "").orEmpty().let { if (it == "🔥 JONATHAN LIVE · FREE FIRE") "" else it })
            setSingleLine(true)
        }
        bottomText = EditText(this).apply {
            hint = "Texto del banner inferior"
            setText(prefs.getString("bottom_text", "").orEmpty().let { if (it == "SEGUIME PARA MÁS PARTIDAS 💜") "" else it })
            setSingleLine(true)
        }
        content.addView(sectionTitle("TEXTO SUPERIOR · OPCIONAL"))
        content.addView(topText, fieldParams())
        content.addView(actionButton("QUITAR TEXTO SUPERIOR") { topText.setText("") })
        content.addView(sectionTitle("TEXTO INFERIOR · OPCIONAL"))
        content.addView(bottomText, fieldParams())
        content.addView(actionButton("QUITAR TEXTO INFERIOR") { bottomText.setText("") })

        content.addView(sectionTitle("ESTILO DE TUS OVERLAYS"))
        val styles = listOf("NEÓN", "CYBER", "GLITCH", "HOLO")
        styles.forEachIndexed { index, name ->
            content.addView(actionButton(if (overlayStyle == index) "✓ $name" else name) {
                overlayStyle = index
                saveSettings()
                Toast.makeText(this, "Estilo $name seleccionado", Toast.LENGTH_SHORT).show()
            })
        }

        content.addView(sectionTitle("TUS IMÁGENES · HASTA 3"))
        for (i in 0..2) addImageEditor(content, i, prefs)

        content.addView(sectionTitle("COLORES GAMER"))
        val palette = listOf(
            "VIOLETA" to 0xDD6545D8.toInt(), "AZUL" to 0xDD1769AA.toInt(),
            "ROSA" to 0xDDC13D85.toInt(), "CIAN" to 0xDD00AFC8.toInt(),
            "VERDE" to 0xDD27965B.toInt(), "ROJO" to 0xDDC43B48.toInt()
        )
        palette.chunked(3).forEach { group ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { (name, color) ->
                line.addView(Button(this).apply {
                    text = name
                    setOnClickListener {
                        bannerColor = color
                        preview.invalidate()
                        saveSettings()
                        Toast.makeText(this@MainActivity, "Color aplicado", Toast.LENGTH_SHORT).show()
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            content.addView(line)
        }

        content.addView(actionButton("GUARDAR CAMBIOS") {
            saveSettings()
            Toast.makeText(this, "Diseño guardado", Toast.LENGTH_SHORT).show()
        })
        content.addView(actionButton("ACTIVAR / ACTUALIZAR BANNERS") {
            saveSettings()
            activateOverlay()
        })
        content.addView(actionButton("DETENER BANNERS") {
            stopService(Intent(this, OverlayService::class.java))
        })

        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            addView(content)
        }
        setContentView(scroll)
    }

    private fun addImageEditor(root: LinearLayout, index: Int, prefs: android.content.SharedPreferences) {
        val n = index + 1
        root.addView(sectionTitle("Imagen $n"))
        val status = TextView(this).apply {
            text = if (imageUris[index] == null) "No hay imagen seleccionada" else "Imagen seleccionada"
            setTextColor(0xFFBEB8D8.toInt())
            textSize = 13f
        }
        labels[index] = status
        root.addView(status)
        root.addView(actionButton(if (imageUris[index] == null) "ELEGIR IMAGEN $n" else "CAMBIAR IMAGEN $n") { chooseImage(index) })
        root.addView(actionButton("QUITAR IMAGEN $n") {
            imageUris[index] = null
            prefs.edit().remove("image_uri_$n").apply()
            labels[index]?.text = "No hay imagen seleccionada"
            preview.reloadImages()
            saveSettings()
        })
        val schedule = CheckBox(this).apply {
            text = "Programar aparición automática"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("img_${n}_schedule", false)
            setOnCheckedChangeListener { _, _ -> saveSettings() }
        }
        scheduleChecks[index] = schedule
        root.addView(schedule)
        addSlider(root, index, "show", "Minutos visible", prefs.getInt("img_${n}_show_min", 1), 60, 1)
        addSlider(root, index, "hide", "Minutos oculta", prefs.getInt("img_${n}_hide_min", 1), 60, 1)
        addSlider(root, index, "x", "Posición horizontal", prefs.getInt("img_${n}_x", 5), 100)
        addSlider(root, index, "y", "Posición vertical", prefs.getInt("img_${n}_y", 15 + index * 12), 100)
        addSlider(root, index, "w", "Ancho", prefs.getInt("img_${n}_w", 35), 100)
        addSlider(root, index, "h", "Alto", prefs.getInt("img_${n}_h", 18), 60)
    }

    private fun addSlider(root: LinearLayout, index: Int, key: String, title: String, initial: Int, max: Int, min: Int = 0) {
        val label = TextView(this).apply { setTextColor(Color.WHITE); textSize = 13f }
        root.addView(label)
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = (initial - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val actual = progress + min
                    label.text = if (key == "show" || key == "hide") "$title: $actual min" else "$title: $actual%"
                    preview.invalidate()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) { saveSettings() }
            })
        }
        label.text = if (key == "show" || key == "hide") "$title: ${bar.progress + min} min" else "$title: ${bar.progress}%"
        seekBars[index][key] = bar
        root.addView(bar)
    }

    private fun chooseImage(index: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, 41 + index)
    }

    @Deprecated("Deprecated Android callback kept for device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val index = requestCode - 41
        if (index in 0..2 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
            imageUris[index] = uri.toString()
            labels[index]?.text = "Imagen seleccionada"
            preview.reloadImages()
            saveSettings()
            Toast.makeText(this, "Imagen cargada. Tocala en la vista previa para moverla.", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveSettings() {
        val edit = getSharedPreferences("overlay_settings", MODE_PRIVATE).edit()
            .putString("top_text", topText.text.toString())
            .putString("bottom_text", bottomText.text.toString())
            .putInt("color", bannerColor)
            .putInt("overlay_style", overlayStyle)
        for (i in 0..2) {
            val n = i + 1
            edit.putString("image_uri_$n", imageUris[i])
            edit.putBoolean("img_${n}_schedule", scheduleChecks[i]?.isChecked ?: false)
            edit.putInt("img_${n}_show_min", (seekBars[i]["show"]?.progress ?: 0) + 1)
            edit.putInt("img_${n}_hide_min", (seekBars[i]["hide"]?.progress ?: 0) + 1)
            edit.putInt("img_${n}_x", seekBars[i]["x"]?.progress ?: 5)
            edit.putInt("img_${n}_y", seekBars[i]["y"]?.progress ?: (15 + i * 12))
            edit.putInt("img_${n}_w", seekBars[i]["w"]?.progress ?: 35)
            edit.putInt("img_${n}_h", seekBars[i]["h"]?.progress ?: 18)
        }
        edit.apply()
    }

    private fun syncSliders(index: Int, x: Int, y: Int, w: Int, h: Int) {
        seekBars[index]["x"]?.progress = x.coerceIn(0, 100)
        seekBars[index]["y"]?.progress = y.coerceIn(0, 100)
        seekBars[index]["w"]?.progress = w.coerceIn(5, 100)
        seekBars[index]["h"]?.progress = h.coerceIn(5, 60)
    }

    private inner class TouchPreview : View(this@MainActivity) {
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF080817.toInt() }
        private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF17142B.toInt() }
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat(); color = 0xFF9C85FF.toInt() }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = dp(12).toFloat(); isFakeBoldText = true }
        private val bitmaps = arrayOfNulls<Bitmap>(3)
        private var selected = -1
        private var lastX = 0f
        private var lastY = 0f
        private var pinchStart = 0f
        private var startW = 0
        private var startH = 0

        fun reloadImages() {
            for (i in 0..2) {
                bitmaps[i] = imageUris[i]?.let { raw ->
                    runCatching { contentResolver.openInputStream(Uri.parse(raw))?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
                }
            }
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
            val desiredHeight = (availableWidth * 9f / 16f).toInt()
            setMeasuredDimension(availableWidth, resolveSize(desiredHeight, heightMeasureSpec))
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(16).toFloat(), dp(16).toFloat(), bg)
            val topRect = RectF(dp(8).toFloat(), dp(8).toFloat(), width - dp(8).toFloat(), dp(43).toFloat())
            box.color = bannerColor
            if (topText.text.isNotBlank()) canvas.drawRoundRect(topRect, dp(8).toFloat(), dp(8).toFloat(), box)
            if (topText.text.isNotBlank()) canvas.drawText(topText.text.toString().take(34), dp(16).toFloat(), dp(30).toFloat(), textPaint)
            val bottomRect = RectF(dp(8).toFloat(), height - dp(43).toFloat(), width - dp(8).toFloat(), height - dp(8).toFloat())
            if (bottomText.text.isNotBlank()) canvas.drawRoundRect(bottomRect, dp(8).toFloat(), dp(8).toFloat(), box)
            if (bottomText.text.isNotBlank()) canvas.drawText(bottomText.text.toString().take(34), dp(16).toFloat(), height - dp(22).toFloat(), textPaint)
            for (i in 0..2) {
                val x = seekBars.getOrNull(i)?.get("x")?.progress ?: 5
                val y = seekBars.getOrNull(i)?.get("y")?.progress ?: (15 + i * 12)
                val w = seekBars.getOrNull(i)?.get("w")?.progress ?: 35
                val h = seekBars.getOrNull(i)?.get("h")?.progress ?: 18
                if (imageUris[i] == null) continue
                val safeX = x.coerceIn(0, 100 - w.coerceIn(5, 100))
                val safeY = y.coerceIn(0, 100 - h.coerceIn(5, 60))
                val rect = RectF(width * safeX / 100f, height * safeY / 100f, width * (safeX + w) / 100f, height * (safeY + h) / 100f)
                bitmaps[i]?.let { canvas.drawBitmap(it, null, rect, Paint(Paint.ANTI_ALIAS_FLAG)) }
                if (selected == i) canvas.drawRoundRect(rect, dp(5).toFloat(), dp(5).toFloat(), border)
            }
            if (imageUris.all { it == null }) {
                textPaint.textSize = dp(13).toFloat()
                canvas.drawText("TU VISTA PREVIA", dp(16).toFloat(), height / 2f, textPaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x; lastY = event.y
                    selected = (2 downTo 0).firstOrNull { i ->
                        if (imageUris[i] == null) false else {
                            val x = seekBars[i]["x"]?.progress ?: 5
                            val y = seekBars[i]["y"]?.progress ?: (15 + i * 12)
                            val w = seekBars[i]["w"]?.progress ?: 35
                            val h = seekBars[i]["h"]?.progress ?: 18
                            event.x in (width * x / 100f)..(width * (x + w) / 100f) &&
                                event.y in (height * y / 100f)..(height * (y + h) / 100f)
                        }
                    } ?: -1
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> if (selected >= 0 && event.pointerCount >= 2) {
                    pinchStart = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                    startW = seekBars[selected]["w"]?.progress ?: 35
                    startH = seekBars[selected]["h"]?.progress ?: 18
                    return true
                }
                MotionEvent.ACTION_MOVE -> if (selected >= 0) {
                    if (event.pointerCount >= 2 && pinchStart > 0f) {
                        val distance = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                        val factor = (distance / pinchStart).coerceIn(0.5f, 2.5f)
                        seekBars[selected]["w"]?.progress = (startW * factor).toInt().coerceIn(5, 100)
                        seekBars[selected]["h"]?.progress = (startH * factor).toInt().coerceIn(5, 60)
                    } else {
                        val dx = ((event.x - lastX) / width * 100).toInt()
                        val dy = ((event.y - lastY) / height * 100).toInt()
                        val xBar = seekBars[selected]["x"]
                        val yBar = seekBars[selected]["y"]
                        val wPct = seekBars[selected]["w"]?.progress ?: 35
                        val hPct = seekBars[selected]["h"]?.progress ?: 18
                        // Keep the complete image inside the preview, including all four screen edges.
                        xBar?.progress = ((xBar?.progress ?: 0) + dx).coerceIn(0, 100 - wPct.coerceIn(5, 100))
                        yBar?.progress = ((yBar?.progress ?: 0) + dy).coerceIn(0, 100 - hPct.coerceIn(5, 60))
                        lastX = event.x; lastY = event.y
                    }
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                    if (selected >= 0) saveSettings()
                    pinchStart = 0f
                    return true
                }
            }
            return true
        }
    }

    private fun activateOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        stopService(Intent(this, OverlayService::class.java))
        val intent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    private fun sectionTitle(text: String) = TextView(this).apply {
        this.text = text; textSize = 16f; setTextColor(0xFF9C85FF.toInt()); setPadding(0, 16, 0, 5)
    }
    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text; setOnClickListener { action() }; layoutParams = buttonParams()
    }
    private fun fieldParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 }
    private fun buttonParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 6 }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
