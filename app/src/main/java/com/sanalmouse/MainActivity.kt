package com.sanalmouse

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var toggleBtn: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(MouseService.PREFS, Context.MODE_PRIVATE)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(32), dp(20), dp(32))
        }

        fun text(t: String, size: Float = 15f, bold: Boolean = false) = TextView(this).apply {
            text = t
            textSize = size
            setTextColor(Color.parseColor("#202124"))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(6), 0, dp(6))
        }

        col.addView(text("Sanal Mouse", 26f, true))
        status = text("", 16f, true)
        col.addView(status)

        col.addView(text(
            "Kurulum:\n" +
            "1. Aşağıdaki düğmeyle Erişilebilirlik ayarlarını aç.\n" +
            "2. \"Yüklü uygulamalar\" altında Sanal Mouse'u bul ve aç.\n" +
            "3. Ekranda imleç ve touchpad belirir.\n\n" +
            "Kullanım:\n" +
            "• Touchpad'de 1 parmak kaydır → imleç hareket eder\n" +
            "• 1 parmak dokun veya Sol tuş → sol tık\n" +
            "• 2 parmak dokun veya Sağ tuş → sağ tık (uzun basma)\n" +
            "• 2 parmak kaydır veya sağdaki şerit → sayfa kaydırma\n" +
            "• Sol tuşu basılı tut + touchpad'de kaydır → sürükle bırak\n" +
            "• \"⠿ Mouse\" yazısından tutup paneli taşı, — ile küçült, ✕ ile kapat\n" +
            "• ◀ = Geri\n\n" +
            "Kapattıktan sonra tekrar açmak için ekrandaki erişilebilirlik düğmesini veya bu uygulamadaki düğmeyi kullan."
        ))

        col.addView(Button(this).apply {
            text = "Erişilebilirlik ayarlarını aç"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        toggleBtn = Button(this).apply {
            setOnClickListener {
                MouseService.instance?.toggle()
                refresh()
            }
        }
        col.addView(toggleBtn)

        // Hassasiyet
        val sensLabel = text("", 15f, true)
        col.addView(sensLabel)
        val sens = SeekBar(this).apply {
            max = 19
            progress = prefs.getInt("sens", 8) - 1
        }
        fun updSens() { sensLabel.text = "İmleç hızı: ${sens.progress + 1}" }
        updSens()
        sens.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                prefs.edit().putInt("sens", p + 1).apply(); updSens()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        col.addView(sens)

        // Panel boyutu
        val sizeLabel = text("", 15f, true)
        col.addView(sizeLabel)
        val size = SeekBar(this).apply {
            max = 200          // 220..420 dp genişlik
            progress = prefs.getInt("panelWidth", 300) - 220
        }
        fun updSize() { sizeLabel.text = "Panel genişliği: ${size.progress + 220} dp (uygulamak için gizle/göster)" }
        updSize()
        size.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val w = p + 220
                prefs.edit().putInt("panelWidth", w).putInt("padHeight", (w * 0.57f).toInt()).apply()
                updSize()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        col.addView(size)

        col.addView(CheckBox(this).apply {
            text = "Kaydırma yönünü ters çevir"
            isChecked = prefs.getBoolean("invert", false)
            setOnCheckedChangeListener { _, c -> prefs.edit().putBoolean("invert", c).apply() }
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(col)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val svc = MouseService.instance
        if (svc == null) {
            status.text = "● Servis kapalı — erişilebilirlikten aç"
            status.setTextColor(Color.parseColor("#C62828"))
            toggleBtn.isEnabled = false
            toggleBtn.text = "Mouse'u göster"
        } else {
            status.text = "● Servis çalışıyor"
            status.setTextColor(Color.parseColor("#2E7D32"))
            toggleBtn.isEnabled = true
            toggleBtn.text = if (svc.isShowing) "Mouse'u gizle" else "Mouse'u göster"
        }
        status.gravity = Gravity.START
    }
}
