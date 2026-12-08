package com.dpbypass

import android.util.Log
import com.dpbypass.hook.BiometricBypassHook
import com.dpbypass.hook.FingerprintBypassHook
import com.dpbypass.prefs.Prefs
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

internal const val TAG = "DpBypass"
private const val TARGET_PACKAGE = "com.android.systemui"

@PublishedApi
internal lateinit var module: DpBypassModule

class DpBypassModule : XposedModule() {
    private lateinit var processName: String

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        module = this
        processName = param.processName
        log(Log.INFO, TAG, "loaded version=${BuildConfig.VERSION_NAME} proc=$processName")
    }

    override fun onPackageReady(param: PackageReadyParam) {
        when {
            param.packageName == BuildConfig.APPLICATION_ID -> hookSelf(param)
            processName == TARGET_PACKAGE && param.isFirstPackage -> hookSystemUi(param)
        }
    }

    // Hook our own MainActivity.isModuleActive() to return true so the UI shows "Active"
    private fun hookSelf(param: PackageReadyParam) {
        runCatching {
            val mainClass = param.classLoader.loadClass("com.dpbypass.ui.MainActivity")
            val method = mainClass.getDeclaredMethod("isModuleActive")
            hook(method).intercept { true }
            log(Log.INFO, TAG, "self-hook applied — module reports active")
        }.onFailure {
            log(Log.WARN, TAG, "self-hook failed: ${it.message}")
        }
    }

    private fun hookSystemUi(param: PackageReadyParam) {
        val prefs = runCatching {
            getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        }.getOrNull()

        if (prefs != null && !prefs.getBoolean(Prefs.KEY_ENABLED, Prefs.DEFAULT_ENABLED)) {
            log(Log.INFO, TAG, "module disabled by user setting")
            return
        }

        if (prefs == null || prefs.getBoolean(Prefs.KEY_BIOMETRIC_BYPASS, Prefs.DEFAULT_BIOMETRIC_BYPASS)) {
            runCatching {
                BiometricBypassHook.hook(param.classLoader, prefs ?: fallbackPrefs())
            }.onFailure {
                log(Log.ERROR, TAG, "biometric hook failed", it)
            }
        }

        if (prefs != null && prefs.getBoolean(Prefs.KEY_FINGERPRINT_BYPASS, Prefs.DEFAULT_FINGERPRINT_BYPASS)) {
            runCatching {
                FingerprintBypassHook.hook(param.classLoader, prefs)
            }.onFailure {
                log(Log.ERROR, TAG, "fingerprint hook failed", it)
            }
        }
    }

    // Returns an in-memory prefs with all defaults if cross-process access fails
    private fun fallbackPrefs(): android.content.SharedPreferences =
        android.preference.PreferenceManager.getDefaultSharedPreferences(this)
}
