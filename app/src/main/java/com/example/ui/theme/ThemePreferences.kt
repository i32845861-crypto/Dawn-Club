package com.example.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themePrefsDataStore by preferencesDataStore(name = "dawnclub_theme_prefs")

class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext
    private val keyDarkTheme = booleanPreferencesKey("dark_theme_enabled")

    val darkThemeFlow: Flow<Boolean> = appContext.themePrefsDataStore.data.map { prefs ->
        prefs[keyDarkTheme] ?: true
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        appContext.themePrefsDataStore.edit { prefs ->
            prefs[keyDarkTheme] = enabled
        }
    }
}
