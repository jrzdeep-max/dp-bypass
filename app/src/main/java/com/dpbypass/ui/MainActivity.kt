package com.dpbypass.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.dpbypass.R
import com.dpbypass.prefs.Prefs

class MainActivity : AppCompatActivity() {

    // Hooked by DpBypassModule to return true when Xposed is active
    fun isModuleActive(): Boolean = false

    private lateinit var prefs: android.content.SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)

        setupStatusBanner()
        setupToggles()
        setupDelaySlider()
        setupButtons()
    }

    override fun onResume() {
        super.onResume()
        setupStatusBanner()
    }

    private fun setupStatusBanner() {
        val statusText = findViewById<TextView>(R.id.tv_module_status)
        val statusCard = findViewById<androidx.cardview.widget.CardView>(R.id.card_status)

        if (isModuleActive()) {
            statusText.text = getString(R.string.module_active)
            statusCard.setCardBackgroundColor(getColor(R.color.dp_active_bg))
        } else {
            statusText.text = getString(R.string.module_inactive)
            statusCard.setCardBackgroundColor(getColor(R.color.dp_inactive_bg))
        }
    }

    private fun setupToggles() {
        bindSwitch(R.id.sw_enabled, Prefs.KEY_ENABLED, Prefs.DEFAULT_ENABLED)
        bindSwitch(R.id.sw_biometric, Prefs.KEY_BIOMETRIC_BYPASS, Prefs.DEFAULT_BIOMETRIC_BYPASS)
        bindSwitch(R.id.sw_fingerprint, Prefs.KEY_FINGERPRINT_BYPASS, Prefs.DEFAULT_FINGERPRINT_BYPASS)
        bindSwitch(R.id.sw_haptic, Prefs.KEY_HAPTIC_ENABLED, Prefs.DEFAULT_HAPTIC_ENABLED)
    }

    private fun bindSwitch(viewId: Int, prefKey: String, default: Boolean) {
        val sw = findViewById<Switch>(viewId)
        sw.isChecked = prefs.getBoolean(prefKey, default)
        sw.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(prefKey, checked).apply()
        }
    }

    private fun setupDelaySlider() {
        val seekBar = findViewById<SeekBar>(R.id.seekbar_delay)
        val label = findViewById<TextView>(R.id.tv_delay_value)

        val current = prefs.getInt(Prefs.KEY_BYPASS_DELAY_MS, Prefs.DEFAULT_BYPASS_DELAY_MS)
        seekBar.max = 20  // 0–1000ms in steps of 50
        seekBar.progress = current / 50

        fun updateLabel(value: Int) {
            label.text = getString(R.string.label_delay_ms, value)
        }
        updateLabel(current)

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                val ms = progress * 50
                updateLabel(ms)
                if (fromUser) prefs.edit().putInt(Prefs.KEY_BYPASS_DELAY_MS, ms).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar) = Unit
            override fun onStopTrackingTouch(sb: SeekBar) = Unit
        })
    }

    private fun setupButtons() {
        findViewById<Button>(R.id.btn_restart_sysui).setOnClickListener {
            restartSystemUi()
        }

        val versionLabel = findViewById<TextView>(R.id.tv_version)
        versionLabel.text = getString(R.string.about_version, com.dpbypass.BuildConfig.VERSION_NAME)
    }

    private fun restartSystemUi() {
        AlertDialog.Builder(this)
            .setTitle(R.string.btn_restart_sysui)
            .setMessage(R.string.restart_confirm_msg)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                runCatching {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.android.systemui"))
                    Toast.makeText(this, R.string.restart_sent, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this, R.string.restart_failed, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
