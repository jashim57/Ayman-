package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aymanDataStore by preferencesDataStore(name = "ayman_call_prefs")

class PreferencesManager(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_mode")
    private val langKey = stringPreferencesKey("app_language")

    val themeMode: Flow<AppThemeMode> = context.aymanDataStore.data.map { prefs ->
        val raw = prefs[themeKey]
        AppThemeMode.entries.firstOrNull { it.key == raw } ?: AppThemeMode.SYSTEM
    }

    val language: Flow<AppLanguage> = context.aymanDataStore.data.map { prefs ->
        val raw = prefs[langKey]
        AppLanguage.entries.firstOrNull { it.code == raw } ?: AppLanguage.EN
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.aymanDataStore.edit { it[themeKey] = mode.key }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.aymanDataStore.edit { it[langKey] = language.code }
    }
}
