package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.crewBookPrefsDataStore by preferencesDataStore(name = "crewbook_user_prefs")

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromRaw(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val sheetsTableMode: Boolean = true,
    val slipsTableMode: Boolean = true
)

class UserPreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHEETS_TABLE_MODE = booleanPreferencesKey("sheets_table_mode")
        val SLIPS_TABLE_MODE = booleanPreferencesKey("slips_table_mode")
    }

    val preferencesFlow: Flow<UserPreferences> = context.crewBookPrefsDataStore.data
        .catch { ex ->
            if (ex is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw ex
            }
        }
        .map { prefs ->
            UserPreferences(
                themeMode = AppThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
                sheetsTableMode = prefs[Keys.SHEETS_TABLE_MODE] ?: true,
                slipsTableMode = prefs[Keys.SLIPS_TABLE_MODE] ?: true
            )
        }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.crewBookPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSheetsTableMode(tableMode: Boolean) {
        context.crewBookPrefsDataStore.edit { it[Keys.SHEETS_TABLE_MODE] = tableMode }
    }

    suspend fun setSlipsTableMode(tableMode: Boolean) {
        context.crewBookPrefsDataStore.edit { it[Keys.SLIPS_TABLE_MODE] = tableMode }
    }
}
