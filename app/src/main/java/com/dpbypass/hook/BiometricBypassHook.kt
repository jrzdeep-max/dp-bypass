package com.dpbypass.hook

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.View
import android.widget.Button
import com.dpbypass.TAG
import com.dpbypass.module
import com.dpbypass.prefs.Prefs
import java.lang.reflect.Field
import java.lang.reflect.Method

object BiometricBypassHook {
    private val TARGET_CLASSES = listOf(
        "com.android.systemui.biometrics.prompt.ui.AuthContainerView",
        "com.android.systemui.biometrics.AuthContainerView",
    )
    private const val TARGET_METHOD = "onDialogAnimatedIn"
    private const val CONFIG_FIELD = "mConfig"
    private const val OP_PACKAGE_FIELD = "mOpPackageName"
    private const val BUTTON_CONFIRM_ID = "button_confirm"
    private const val MAX_WAIT_MS = 1_500L

    private var configField: Field? = null
    private var opPackageNameField: Field? = null

    @Volatile
    private var confirmButtonId: Int = 0

    fun hook(classLoader: ClassLoader, prefs: SharedPreferences?) {
        val targetClass = TARGET_CLASSES.firstNotNullOfOrNull { name ->
            runCatching { classLoader.loadClass(name) }.getOrNull()
        } ?: throw ClassNotFoundException("AuthContainerView not found in $TARGET_CLASSES")

        val targetMethod = targetClass.zeroArgMethodByBaseName(TARGET_METHOD)
            ?: throw NoSuchMethodException("no $TARGET_METHOD on ${targetClass.name}")

        configField = targetClass.fieldByBaseName(CONFIG_FIELD)
        opPackageNameField = configField?.type?.fieldByBaseName(OP_PACKAGE_FIELD)
        if (opPackageNameField == null) {
            module.log(Log.WARN, TAG, "op package field unresolved")
        }

        module.hook(targetMethod).intercept { chain ->
            chain.proceed()

            val authView = chain.thisObject as? View ?: return@intercept null

            if (!(prefs?.getBoolean(Prefs.KEY_BIOMETRIC_BYPASS, Prefs.DEFAULT_BIOMETRIC_BYPASS) ?: Prefs.DEFAULT_BIOMETRIC_BYPASS)) {
                return@intercept null
            }

            if (confirmButtonId == 0) {
                val ctx = authView.context
                @SuppressLint("DiscouragedApi")
                val id = ctx.resources.getIdentifier(BUTTON_CONFIRM_ID, "id", ctx.packageName)
                confirmButtonId = id
            }

            val buttonId = confirmButtonId
            val opPkg = readOpPackageName(authView)
            val delayMs = (prefs?.getInt(Prefs.KEY_BYPASS_DELAY_MS, Prefs.DEFAULT_BYPASS_DELAY_MS) ?: Prefs.DEFAULT_BYPASS_DELAY_MS).toLong()
            val haptic = prefs?.getBoolean(Prefs.KEY_HAPTIC_ENABLED, Prefs.DEFAULT_HAPTIC_ENABLED) ?: Prefs.DEFAULT_HAPTIC_ENABLED

            if (buttonId == 0) {
                module.log(Log.WARN, TAG, "confirm button id not found pkg=$opPkg")
                return@intercept null
            }

            val startMs = SystemClock.uptimeMillis()

            if (delayMs > 0) {
                Handler(Looper.getMainLooper()).postDelayed({
                    if (!clickConfirm(authView, buttonId, opPkg, startMs, haptic)) {
                        retryUntilShown(authView, buttonId, opPkg, startMs, haptic)
                    }
                }, delayMs)
            } else {
                if (!clickConfirm(authView, buttonId, opPkg, startMs, haptic)) {
                    retryUntilShown(authView, buttonId, opPkg, startMs, haptic)
                }
            }
            null
        }

        module.log(Log.INFO, TAG, "biometric hook applied: ${targetClass.name}#${targetMethod.name}")
    }

    private fun Class<*>.zeroArgMethodByBaseName(base: String): Method? {
        val zero = declaredMethods.filter { it.parameterCount == 0 }
        return zero.firstOrNull { it.name == base }
            ?: zero.firstOrNull { it.name.startsWith("$base\$") }
    }

    private fun Class<*>.fieldByBaseName(base: String): Field? =
        (declaredFields.firstOrNull { it.name == base }
            ?: declaredFields.firstOrNull { it.name.startsWith("$base\$") })
            ?.apply { isAccessible = true }

    private fun readOpPackageName(view: View): String =
        runCatching {
            val config = configField?.get(view) ?: return@runCatching null
            opPackageNameField?.get(config) as? String
        }.getOrNull() ?: "unknown"

    private fun clickConfirm(
        parent: View,
        buttonId: Int,
        opPkg: String,
        startMs: Long,
        haptic: Boolean,
    ): Boolean {
        val btn = parent.findViewById<Button?>(buttonId)
        if (btn == null || !btn.isShown) return false
        btn.performClick()
        if (haptic) triggerHaptic(parent)
        val latency = SystemClock.uptimeMillis() - startMs
        module.log(Log.INFO, TAG, "confirmed pkg=$opPkg latencyMs=$latency")
        return true
    }

    private fun retryUntilShown(
        parent: View,
        buttonId: Int,
        opPkg: String,
        startMs: Long,
        haptic: Boolean,
    ) {
        parent.postOnAnimation {
            if (clickConfirm(parent, buttonId, opPkg, startMs, haptic)) return@postOnAnimation
            val elapsed = SystemClock.uptimeMillis() - startMs
            if (elapsed >= MAX_WAIT_MS) {
                module.log(Log.WARN, TAG, "button not shown after ${elapsed}ms pkg=$opPkg")
                return@postOnAnimation
            }
            retryUntilShown(parent, buttonId, opPkg, startMs, haptic)
        }
    }

    internal fun triggerHaptic(view: View) {
        runCatching {
            @Suppress("DEPRECATION")
            val vib = view.context.getSystemService("vibrator") as? Vibrator
            vib?.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
