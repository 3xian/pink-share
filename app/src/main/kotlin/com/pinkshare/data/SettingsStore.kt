package com.pinkshare.data

import android.content.Context
import android.os.Build

data class Settings(
    val port: Int,
    val allowUpload: Boolean,
    val deviceName: String
)

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("pinkshare", Context.MODE_PRIVATE)

    val port: Int get() = prefs.getInt(KEY_PORT, DEFAULT_PORT)

    val allowUpload: Boolean get() = prefs.getBoolean(KEY_ALLOW_UPLOAD, true)

    val deviceName: String get() = prefs.getString(KEY_DEVICE_NAME, null) ?: Build.MODEL ?: "PinkShare"

    fun current(): Settings = Settings(port, allowUpload, deviceName)

    fun setPort(value: Int) {
        prefs.edit().putInt(KEY_PORT, value.coerceIn(1024, 65535)).apply()
    }

    fun setAllowUpload(value: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_UPLOAD, value).apply()
    }

    fun setDeviceName(value: String) {
        prefs.edit().putString(KEY_DEVICE_NAME, value.trim().take(24)).apply()
    }

    private companion object {
        const val KEY_PORT = "port"
        const val KEY_ALLOW_UPLOAD = "allow_upload"
        const val KEY_DEVICE_NAME = "device_name"
        const val DEFAULT_PORT = 8080
    }
}
