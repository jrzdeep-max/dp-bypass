package com.dpbypass.hook

import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Button
import com.dpbypass.TAG
import com.dpbypass.module
import com.dpbypass.prefs.Prefs

object FingerprintBypassHook {
    private val TARGET_CLASSES = listOf(
        "com.android.systemui.biometrics.AuthBiometricFingerprintView",
        "com.android.systemui.biometrics.FingerprintDialogView",
        "com.android.systemui.biometrics.UdfpsKeyguardView",
        "com.android.systemui.biometrics.UdfpsKeyguardViewLegacy",
    )
    private const val CONFIRM_BUTTON_ID = "button_confirm"

    fun hook(classLoader: ClassLoader, prefs: SharedPreferences?) {
        var hookedCount = 0

        for (className in TARGET_CLASSES) {
            runCatching {
                val cls = classLoader.loadClass(className)

                val method = cls.declaredMethods.firstOrNull { m ->
                    (m.name == "onAuthenticationSucceeded" || m.name.startsWith("onAuthenticationSucceeded\$")) &&
                        m.parameterCount == 0
                } ?: cls.declaredMethods.firstOrNull { m ->
                    m.name.startsWith("onAuthenticationSucceeded") && m.parameterCount <= 1
                } ?: return@runCatching

                module.hook(method).intercept { chain ->
                    val result = chain.proceed()

                    if (!(prefs?.getBoolean(Prefs.KEY_FINGERPRINT_BYPASS, Prefs.DEFAULT_FINGERPRINT_BYPASS) ?: Prefs.DEFAULT_FINGERPRINT_BYPASS)) {
                        return@intercept result
                    }

                    val view = chain.thisObject as? View ?: return@intercept result
                    tryAutoConfirm(view, prefs)
                    result
                }

                module.log(Log.INFO, TAG, "fingerprint hook applied: ${cls.simpleName}#${method.name}")
                hookedCount++
            }.onFailure {
                module.log(Log.DEBUG, TAG, "fingerprint class unavailable: $className")
            }
        }

        if (hookedCount == 0) {
            module.log(Log.WARN, TAG, "no fingerprint hook targets found on this ROM")
        }
    }

    private fun tryAutoConfirm(view: View, prefs: SharedPreferences?) {
        runCatching {
            @android.annotation.SuppressLint("DiscouragedApi")
            val btnId = view.context.resources.getIdentifier(CONFIRM_BUTTON_ID, "id", view.context.packageName)
            if (btnId == 0) return

            val startMs = SystemClock.uptimeMillis()
            val haptic = prefs?.getBoolean(Prefs.KEY_HAPTIC_ENABLED, Prefs.DEFAULT_HAPTIC_ENABLED) ?: Prefs.DEFAULT_HAPTIC_ENABLED

            fun clickOrRetry() {
                val btn = view.findViewById<Button?>(btnId)
                if (btn != null && btn.isShown) {
                    btn.performClick()
                    if (haptic) BiometricBypassHook.triggerHaptic(view)
                    val latency = SystemClock.uptimeMillis() - startMs
                    module.log(Log.INFO, TAG, "fingerprint confirmed latencyMs=$latency")
                    return
                }
                if (SystemClock.uptimeMillis() - startMs < 1_500L) {
                    view.postOnAnimation { clickOrRetry() }
                }
            }

            view.post { clickOrRetry() }
        }
    }
}
