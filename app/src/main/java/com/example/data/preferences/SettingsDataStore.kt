package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    private object Keys {
        val AVAILABLE_MINUTES = intPreferencesKey("available_minutes")
        val REALITY_TAX_ENABLED = booleanPreferencesKey("reality_tax_enabled")
        val ROUGH_DAY_MODE_ENABLED = booleanPreferencesKey("rough_day_mode_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val APP_PIN_HASH = stringPreferencesKey("app_pin_hash")
        val APP_PIN_SALT = stringPreferencesKey("app_pin_salt")
    }

    val settingsFlow: Flow<UserSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserSettings(
                availableMinutes = (prefs[Keys.AVAILABLE_MINUTES] ?: 360)
                    .coerceIn(CapacityCalculator.MIN_AVAILABLE_MINUTES, CapacityCalculator.MAX_AVAILABLE_MINUTES),
                realityTaxEnabled = prefs[Keys.REALITY_TAX_ENABLED] ?: true,
                roughDayModeEnabled = prefs[Keys.ROUGH_DAY_MODE_ENABLED] ?: false,
                themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                    runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
                } ?: ThemeMode.SYSTEM,
                biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
                appPinHash = prefs[Keys.APP_PIN_HASH],
                appPinSalt = prefs[Keys.APP_PIN_SALT]
            )
        }

    suspend fun getSnapshot(): UserSettings = settingsFlow.first()

    suspend fun setAvailableMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            CapacityCalculator.MIN_AVAILABLE_MINUTES,
            CapacityCalculator.MAX_AVAILABLE_MINUTES
        )
        dataStore.edit { it[Keys.AVAILABLE_MINUTES] = clamped }
    }

    suspend fun setRealityTaxEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REALITY_TAX_ENABLED] = enabled }
    }

    suspend fun setRoughDayModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ROUGH_DAY_MODE_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun setAppPin(hash: String?, salt: String?) {
        dataStore.edit { prefs ->
            if (hash.isNullOrBlank() || salt.isNullOrBlank()) {
                prefs.remove(Keys.APP_PIN_HASH)
                prefs.remove(Keys.APP_PIN_SALT)
            } else {
                prefs[Keys.APP_PIN_HASH] = hash
                prefs[Keys.APP_PIN_SALT] = salt
            }
        }
    }

    suspend fun restoreSettings(settings: UserSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.AVAILABLE_MINUTES] = settings.availableMinutes.coerceIn(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
            prefs[Keys.REALITY_TAX_ENABLED] = settings.realityTaxEnabled
            prefs[Keys.ROUGH_DAY_MODE_ENABLED] = settings.roughDayModeEnabled
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = settings.biometricLockEnabled
            if (!settings.appPinHash.isNullOrBlank() && !settings.appPinSalt.isNullOrBlank()) {
                prefs[Keys.APP_PIN_HASH] = settings.appPinHash
                prefs[Keys.APP_PIN_SALT] = settings.appPinSalt
            } else {
                prefs.remove(Keys.APP_PIN_HASH)
                prefs.remove(Keys.APP_PIN_SALT)
            }
        }
    }
}
