package com.ultron.phone

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.tauri.PermissionState
import app.tauri.annotation.Command
import app.tauri.annotation.Permission
import app.tauri.annotation.PermissionCallback
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin

@TauriPlugin(
    permissions = [Permission(strings = [Manifest.permission.RECORD_AUDIO], alias = "microphone")]
)
class WakePlugin(private val activity: Activity) : Plugin(activity) {
    @Command
    fun start(invoke: Invoke) {
        if (getPermissionState("microphone") != PermissionState.GRANTED) {
            requestPermissionForAlias("microphone", invoke, "micAnswered")
            return
        }
        startService(invoke)
    }

    @PermissionCallback
    private fun micAnswered(invoke: Invoke) {
        if (getPermissionState("microphone") == PermissionState.GRANTED) startService(invoke)
        else invoke.reject("Permissão de microfone negada.")
    }

    private fun startService(invoke: Invoke) {
        try {
            val intent = Intent(activity, WakeWordService::class.java)
            ContextCompat.startForegroundService(activity, intent)
            invoke.resolve(JSObject().apply { put("running", true) })
        } catch (e: Exception) {
            invoke.reject("O Android não permitiu iniciar a escuta. Abra o Ultron e tente novamente.")
        }
    }

    @Command
    fun stop(invoke: Invoke) {
        activity.stopService(Intent(activity, WakeWordService::class.java))
        invoke.resolve(JSObject().apply { put("running", false) })
    }

    @Command
    fun takeCommand(invoke: Invoke) {
        val prefs = activity.getSharedPreferences(WakeWordService.PREFS, Activity.MODE_PRIVATE)
        val command = prefs.getString(WakeWordService.KEY_COMMAND, "").orEmpty()
        val at = prefs.getLong(WakeWordService.KEY_COMMAND_AT, 0L)
        prefs.edit().remove(WakeWordService.KEY_COMMAND).remove(WakeWordService.KEY_COMMAND_AT).apply()
        invoke.resolve(JSObject().apply {
            put("command", if (System.currentTimeMillis() - at < 120_000L) command else "")
        })
    }
}
