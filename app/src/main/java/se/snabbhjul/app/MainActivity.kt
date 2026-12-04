package se.snabbhjul.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Inställningsskärmen: ge tillstånd och slå på/av snabbhjulet. */
class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (24 * dp).toInt()

        fun text(s: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            setPadding(0, 0, 0, (14 * dp).toInt())
        }

        fun button(s: String, onClick: () -> Unit) = Button(this).apply {
            text = s
            isAllCaps = false
            textSize = 16f
            setOnClickListener { onClick() }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        root.addView(text("Snabbhjul", 30f))
        root.addView(text(
            "Dra från fliken i vänsterkanten för att öppna hjulet. Dra mot en app, och vidare utåt " +
                "för dess genvägar. Släpp för att öppna. Släpp i mitten för att avbryta.",
            16f, Color.rgb(183, 188, 203),
        ))
        status = text("", 16f)
        root.addView(status)
        root.addView(button("1. Tillåt att visas ovanpå andra appar") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        root.addView(button("2. Slå på snabbhjulet") { turnOn() })
        root.addView(button("Redigera hjulet") {
            startActivity(Intent(this, EditorActivity::class.java))
        })
        root.addView(button("Stäng av") {
            prefs.edit().putBoolean("on", false).apply()
            WheelService.stop(this)
            refresh()
        })
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(root) })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        if (prefs.getBoolean("on", false) && Settings.canDrawOverlays(this)) WheelService.start(this)
        refresh()
    }

    private fun turnOn() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Gör steg 1 först", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putBoolean("on", true).apply()
        WheelService.start(this)
        refresh()
    }

    private fun refresh() {
        status.text = when {
            !Settings.canDrawOverlays(this) -> "⚠️ Steg 1 saknas: appen får inte visas ovanpå andra appar än."
            prefs.getBoolean("on", false) -> "✅ Snabbhjulet är på. Titta efter fliken i vänsterkanten."
            else -> "Tillståndet är klart. Slå på snabbhjulet."
        }
    }
}
