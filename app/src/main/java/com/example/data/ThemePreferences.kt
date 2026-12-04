package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.connectNowDataStore by preferencesDataStore(name = "connect_now_prefs")

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_preference")
    private val notificationsKey = booleanPreferencesKey("notifications_enabled")

    val themePreference: Flow<String> = context.connectNowDataStore.data.map { prefs ->
        prefs[themeKey] ?: "system"
    }

    val notificationsEnabled: Flow<Boolean> = context.connectNowDataStore.data.map { prefs ->
        prefs[notificationsKey] ?: true
    }

    suspend fun setThemePreference(mode: String) {
        context.connectNowDataStore.edit { prefs ->
            prefs[themeKey] = mode
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.connectNowDataStore.edit { prefs ->
            prefs[notificationsKey] = enabled
        }
    }
}
