package com.dpbypass

import android.util.Log
import com.dpbypass.hook.BiometricBypassHook
import com.dpbypass.hook.FingerprintBypassHook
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
        runCatching {
            BiometricBypassHook.hook(param.classLoader, null)
        }.onFailure {
            log(Log.ERROR, TAG, "biometric hook failed", it)
        }

        runCatching {
            FingerprintBypassHook.hook(param.classLoader, null)
        }.onFailure {
            log(Log.ERROR, TAG, "fingerprint hook failed", it)
        }
    }
}
