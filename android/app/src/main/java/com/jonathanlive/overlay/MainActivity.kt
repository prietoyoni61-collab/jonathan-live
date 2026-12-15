package com.jonathanlive.overlay

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(0xFF100F25.toInt())
        }
        root.addView(TextView(this).apply {
            text = "JONATHAN LIVE"
            textSize = 28f
            setTextColor(0xFF9C85FF.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Banners flotantes para tus directos"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 12, 0, 24)
        })
        root.addView(Button(this).apply {
            text = "ACTIVAR BANNERS"
            setOnClickListener { activateOverlay() }
        })
        root.addView(Button(this).apply {
            text = "DETENER BANNERS"
            setOnClickListener { stopService(Intent(this@MainActivity, OverlayService::class.java)) }
        })
        setContentView(root)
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

    override fun onResume() {
        super.onResume()
        // The user can return here after granting the Android "display over other apps" permission.
    }
}
