package com.jonathanlive.overlay

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var topText: EditText
    private lateinit var bottomText: EditText
    private var bannerColor: Int = 0xDD6545D8.toInt()
    private val imageUris = arrayOfNulls<String>(3)
    private val labels = arrayOfNulls<TextView>(3)
    private val seekBars = Array(3) { mutableMapOf<String, SeekBar>() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("overlay_settings", MODE_PRIVATE)
        bannerColor = prefs.getInt("color", bannerColor)
        for (i in 0..2) imageUris[i] = prefs.getString("image_uri_${i + 1}", null)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 24, 20, 28)
            setBackgroundColor(0xFF100F25.toInt())
        }
        content.addView(TextView(this).apply {
            text = "JONATHAN LIVE"
            textSize = 28f
            setTextColor(0xFF9C85FF.toInt())
        })
        content.addView(TextView(this).apply {
            text = "Personalizá tus banners e imágenes"
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 10, 0, 18)
        })

        topText = EditText(this).apply {
            hint = "Texto del banner superior"
            setText(prefs.getString("top_text", "🔥 JONATHAN LIVE · FREE FIRE"))
            setSingleLine(true)
        }
        bottomText = EditText(this).apply {
            hint = "Texto del banner inferior"
            setText(prefs.getString("bottom_text", "SEGUIME PARA MÁS PARTIDAS 💜"))
            setSingleLine(true)
        }
        content.addView(topText, fieldParams())
        content.addView(bottomText, fieldParams())

        content.addView(sectionTitle("Imágenes flotantes (hasta 3)"))
        for (i in 0..2) addImageEditor(content, i, prefs)

        content.addView(sectionTitle("Color de los banners"))
        val colors = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("VIOLETA" to 0xDD6545D8.toInt(), "AZUL" to 0xDD1769AA.toInt(), "ROSA" to 0xDDC13D85.toInt()).forEach { (label, color) ->
            colors.addView(Button(this).apply {
                text = label
                setOnClickListener { bannerColor = color; saveSettings(); Toast.makeText(this@MainActivity, "Color seleccionado", Toast.LENGTH_SHORT).show() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        content.addView(colors)
        content.addView(actionButton("GUARDAR CAMBIOS") {
            saveSettings()
            Toast.makeText(this, "Cambios guardados", Toast.LENGTH_SHORT).show()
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
            saveSettings()
        })
        addSlider(root, index, "x", "Posición horizontal", prefs.getInt("img_${n}_x", 5), 100)
        addSlider(root, index, "y", "Posición vertical", prefs.getInt("img_${n}_y", 15 + index * 12), 100)
        addSlider(root, index, "w", "Ancho", prefs.getInt("img_${n}_w", 35), 100)
        addSlider(root, index, "h", "Alto", prefs.getInt("img_${n}_h", 18), 60)
    }

    private fun addSlider(root: LinearLayout, index: Int, key: String, title: String, initial: Int, max: Int) {
        val n = index + 1
        val label = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 13f
        }
        root.addView(label)
        val bar = SeekBar(this).apply {
            this.max = max
            progress = initial.coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    label.text = "$title: $progress%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) { saveSettings() }
            })
        }
        label.text = "$title: ${bar.progress}%"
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

    @Deprecated("Deprecated in Android API, retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val index = requestCode - 41
        if (index in 0..2 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
            imageUris[index] = uri.toString()
            labels[index]?.text = "Imagen seleccionada"
            saveSettings()
            Toast.makeText(this, "Imagen ${index + 1} cargada. Activá/actualizá los banners.", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveSettings() {
        val edit = getSharedPreferences("overlay_settings", MODE_PRIVATE).edit()
            .putString("top_text", topText.text.toString().ifBlank { "JONATHAN LIVE" })
            .putString("bottom_text", bottomText.text.toString().ifBlank { "SEGUIME PARA MÁS PARTIDAS" })
            .putInt("color", bannerColor)
        for (i in 0..2) {
            val n = i + 1
            edit.putString("image_uri_$n", imageUris[i])
            edit.putInt("img_${n}_x", seekBars[i]["x"]?.progress ?: 5)
            edit.putInt("img_${n}_y", seekBars[i]["y"]?.progress ?: (15 + i * 12))
            edit.putInt("img_${n}_w", seekBars[i]["w"]?.progress ?: 35)
            edit.putInt("img_${n}_h", seekBars[i]["h"]?.progress ?: 18)
        }
        edit.apply()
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
        this.text = text
        textSize = 16f
        setTextColor(0xFF9C85FF.toInt())
        setPadding(0, 16, 0, 5)
    }

    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        setOnClickListener { action() }
        layoutParams = buttonParams()
    }

    private fun fieldParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 }
    private fun buttonParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 6 }
}
