package com.jonathanlive.overlay

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var topText: EditText
    private lateinit var bottomText: EditText
    private var bannerColor: Int = 0xDD6545D8.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("overlay_settings", MODE_PRIVATE)
        bannerColor = prefs.getInt("color", bannerColor)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 28)
            setBackgroundColor(0xFF100F25.toInt())
        }
        root.addView(TextView(this).apply {
            text = "JONATHAN LIVE"
            textSize = 28f
            setTextColor(0xFF9C85FF.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Personalizá tus banners para el directo"
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 10, 0, 20)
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
        root.addView(topText, fieldParams())
        root.addView(bottomText, fieldParams())
        root.addView(TextView(this).apply {
            text = "Color de los banners"
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 12, 0, 4)
        })
        val colors = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "VIOLETA" to 0xDD6545D8.toInt(),
            "AZUL" to 0xDD1769AA.toInt(),
            "ROSA" to 0xDDC13D85.toInt()
        ).forEach { (label, color) ->
            colors.addView(Button(this).apply {
                text = label
                setOnClickListener {
                    bannerColor = color
                    saveSettings()
                    Toast.makeText(this@MainActivity, "Color seleccionado", Toast.LENGTH_SHORT).show()
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(colors)
        root.addView(Button(this).apply {
            text = "GUARDAR CAMBIOS"
            setOnClickListener {
                saveSettings()
                Toast.makeText(this@MainActivity, "Cambios guardados", Toast.LENGTH_SHORT).show()
            }
        }, buttonParams())
        root.addView(Button(this).apply {
            text = "ACTIVAR BANNERS"
            setOnClickListener {
                saveSettings()
                activateOverlay()
            }
        }, buttonParams())
        root.addView(Button(this).apply {
            text = "DETENER BANNERS"
            setOnClickListener { stopService(Intent(this@MainActivity, OverlayService::class.java)) }
        }, buttonParams())
        setContentView(root)
    }

    private fun fieldParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 8 }

    private fun buttonParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = 8 }

    private fun saveSettings() {
        getSharedPreferences("overlay_settings", MODE_PRIVATE).edit()
            .putString("top_text", topText.text.toString().ifBlank { "JONATHAN LIVE" })
            .putString("bottom_text", bottomText.text.toString().ifBlank { "SEGUIME PARA MÁS PARTIDAS" })
            .putInt("color", bannerColor)
            .apply()
    }

    private fun activateOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
            return
        }
        val intent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }
}
