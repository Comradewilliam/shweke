package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.EmergencyContact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fast synchronous local configuration store used both by UI and by the Home Screen Widget
 * during cold-start emergency launches (no database init delay).
 */
class ConfigPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configFlow = MutableStateFlow(readConfig())
    val configFlow: StateFlow<AppConfig> = _configFlow.asStateFlow()

    fun readConfig(): AppConfig {
        val lang = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.EN.code))
        val defaultMsg = AppConfig.defaultMessageFor(lang)
        return AppConfig(
            emergencyMessage = prefs.getString(KEY_MESSAGE, defaultMsg) ?: defaultMsg,
            primarySimSubId = prefs.getInt(KEY_PRIMARY_SIM, -1),
            autoFallbackSim = prefs.getBoolean(KEY_AUTO_FALLBACK, true),
            gpsTimeoutSeconds = prefs.getInt(KEY_GPS_TIMEOUT, 90),
            language = lang,
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        )
    }

    fun updateConfig(transform: (AppConfig) -> AppConfig): AppConfig {
        val updated = transform(readConfig())
        prefs.edit()
            .putString(KEY_MESSAGE, updated.emergencyMessage)
            .putInt(KEY_PRIMARY_SIM, updated.primarySimSubId)
            .putBoolean(KEY_AUTO_FALLBACK, updated.autoFallbackSim)
            .putInt(KEY_GPS_TIMEOUT, updated.gpsTimeoutSeconds)
            .putString(KEY_LANGUAGE, updated.language.code)
            .putBoolean(KEY_ONBOARDING_DONE, updated.onboardingCompleted)
            .apply()
        _configFlow.value = updated
        return updated
    }

    fun saveContactsMirror(contacts: List<EmergencyContact>) {
        val arr = JSONArray()
        contacts.forEach { contact ->
            val obj = JSONObject()
                .put("id", contact.id)
                .put("name", contact.name)
                .put("phone", contact.phone)
                .put("createdAt", contact.createdAtMillis)
            arr.put(obj)
        }
        prefs.edit()
            .putString(KEY_CONTACTS_MIRROR, arr.toString())
            .apply()
    }

    fun readContactsMirror(): List<EmergencyContact> {
        val raw = prefs.getString(KEY_CONTACTS_MIRROR, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        EmergencyContact(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            phone = obj.optString("phone"),
                            createdAtMillis = obj.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun setWidgetArmedUntil(epochMillis: Long) {
        prefs.edit().putLong(KEY_WIDGET_ARMED_UNTIL, epochMillis).apply()
    }

    fun getWidgetArmedUntil(): Long = prefs.getLong(KEY_WIDGET_ARMED_UNTIL, 0L)

    companion object {
        private const val PREFS_NAME = "dharura_config_prefs"
        private const val KEY_MESSAGE = "emergency_message"
        private const val KEY_PRIMARY_SIM = "primary_sim_sub_id"
        private const val KEY_AUTO_FALLBACK = "auto_fallback_sim"
        private const val KEY_GPS_TIMEOUT = "gps_timeout_seconds"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_CONTACTS_MIRROR = "contacts_mirror_json"
        private const val KEY_WIDGET_ARMED_UNTIL = "widget_armed_until_ms"
    }
}
