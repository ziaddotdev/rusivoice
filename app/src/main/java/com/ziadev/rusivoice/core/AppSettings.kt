package com.ziadev.rusivoice.core

import android.content.Context

/** Small key/value store for the offline/online choice and the optional API key. */
class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("rusivoice", Context.MODE_PRIVATE)

    var mode: String
        get() = prefs.getString(KEY_MODE, MODE_OFFLINE) ?: MODE_OFFLINE
        set(value) = prefs.edit().putString(KEY_MODE, value).apply()

    var pivotThroughEnglish: Boolean
        get() = prefs.getBoolean(KEY_PIVOT, false)
        set(value) = prefs.edit().putBoolean(KEY_PIVOT, value).apply()

    var apiKey: String
        get() = prefs.getString(KEY_API, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_API, value.trim()).apply()

    var voiceName: String
        get() = prefs.getString(KEY_VOICE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_VOICE, value).apply()

    var speechRate: Float
        get() = prefs.getFloat(KEY_RATE, 1f)
        set(value) = prefs.edit().putFloat(KEY_RATE, value).apply()

    var pitch: Float
        get() = prefs.getFloat(KEY_PITCH, 1f)
        set(value) = prefs.edit().putFloat(KEY_PITCH, value).apply()

    val hasApiKey: Boolean get() = apiKey.isNotEmpty()

    companion object {
        const val MODE_OFFLINE = "offline"
        const val MODE_ONLINE = "online"
        private const val KEY_MODE = "mode"
        private const val KEY_PIVOT = "pivot_en"
        private const val KEY_API = "api_key"
        private const val KEY_VOICE = "voice_name"
        private const val KEY_RATE = "speech_rate"
        private const val KEY_PITCH = "pitch"
    }
}
