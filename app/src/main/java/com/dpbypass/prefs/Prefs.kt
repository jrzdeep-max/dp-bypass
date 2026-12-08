package com.dpbypass.prefs

object Prefs {
    const val NAME = "dp_bypass_prefs"
    const val KEY_ENABLED = "enabled"
    const val KEY_BIOMETRIC_BYPASS = "biometric_bypass"
    const val KEY_FINGERPRINT_BYPASS = "fingerprint_bypass"
    const val KEY_BYPASS_DELAY_MS = "bypass_delay_ms"
    const val KEY_HAPTIC_ENABLED = "haptic_enabled"

    const val DEFAULT_ENABLED = true
    const val DEFAULT_BIOMETRIC_BYPASS = true
    const val DEFAULT_FINGERPRINT_BYPASS = false
    const val DEFAULT_BYPASS_DELAY_MS = 0
    const val DEFAULT_HAPTIC_ENABLED = true
}
