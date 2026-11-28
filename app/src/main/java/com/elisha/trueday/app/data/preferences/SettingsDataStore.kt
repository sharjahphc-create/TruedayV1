package com.elisha.trueday.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.ThemeMode
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.WeekdayCapacity
import com.elisha.trueday.app.domain.time.TrueDayClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val clock: TrueDayClock
) {

    internal object Keys {
        val SETTINGS_VERSION = intPreferencesKey("settings_version")
        val AVAILABLE_MINUTES = intPreferencesKey("available_minutes")
        val AVAILABLE_MONDAY = intPreferencesKey("available_minutes_monday")
        val AVAILABLE_TUESDAY = intPreferencesKey("available_minutes_tuesday")
        val AVAILABLE_WEDNESDAY = intPreferencesKey("available_minutes_wednesday")
        val AVAILABLE_THURSDAY = intPreferencesKey("available_minutes_thursday")
        val AVAILABLE_FRIDAY = intPreferencesKey("available_minutes_friday")
        val AVAILABLE_SATURDAY = intPreferencesKey("available_minutes_saturday")
        val AVAILABLE_SUNDAY = intPreferencesKey("available_minutes_sunday")
        val REALITY_TAX_ENABLED = booleanPreferencesKey("reality_tax_enabled")
        val ROUGH_DAY_MODE_ENABLED = booleanPreferencesKey("rough_day_mode_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val APP_PIN_HASH = stringPreferencesKey("app_pin_hash")
        val APP_PIN_SALT = stringPreferencesKey("app_pin_salt")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val SYMBOL_SHORTCUT_USE_COUNT = intPreferencesKey("symbol_shortcut_use_count")
        val QUICK_ADD_HINT_DISMISSED = booleanPreferencesKey("quick_add_hint_dismissed")
        val DAY_START_HOUR = intPreferencesKey("day_start_hour")

        fun keyFor(dayOfWeek: DayOfWeek): Preferences.Key<Int> = when (dayOfWeek) {
            DayOfWeek.MONDAY -> AVAILABLE_MONDAY
            DayOfWeek.TUESDAY -> AVAILABLE_TUESDAY
            DayOfWeek.WEDNESDAY -> AVAILABLE_WEDNESDAY
            DayOfWeek.THURSDAY -> AVAILABLE_THURSDAY
            DayOfWeek.FRIDAY -> AVAILABLE_FRIDAY
            DayOfWeek.SATURDAY -> AVAILABLE_SATURDAY
            DayOfWeek.SUNDAY -> AVAILABLE_SUNDAY
        }

        val ALL_WEEKDAY_KEYS = listOf(
            AVAILABLE_MONDAY,
            AVAILABLE_TUESDAY,
            AVAILABLE_WEDNESDAY,
            AVAILABLE_THURSDAY,
            AVAILABLE_FRIDAY,
            AVAILABLE_SATURDAY,
            AVAILABLE_SUNDAY
        )
    }

    val settingsFlow: Flow<UserSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> fromPreferences(prefs) }

    suspend fun getSnapshot(): UserSettings = settingsFlow.first()

    /**
     * Non-destructive settings upgrade:
     * - Existing users who had a single `available_minutes` value saved keep that value
     *   on all 7 weekdays so nothing changes for them until they edit it.
     * - Fresh installs receive the per-weekday defaults (6h Mon-Fri, 3h Sat-Sun) and 4:00 AM day start.
     */
    suspend fun upgradeSettingsIfNeeded() {
        dataStore.edit { prefs ->
            applyUpgradeToPreferences(prefs)
        }
    }

    suspend fun setAvailableMinutesForDay(dayOfWeek: DayOfWeek, minutes: Int) {
        val clamped = clampMinutes(minutes)
        dataStore.edit { prefs ->
            applyUpgradeToPreferences(prefs)
            prefs[Keys.keyFor(dayOfWeek)] = clamped
            if (dayOfWeek == DayOfWeek.MONDAY) {
                prefs[Keys.AVAILABLE_MINUTES] = clamped
            }
        }
    }

    suspend fun copyMondayToAllWeekdays() {
        dataStore.edit { prefs ->
            applyUpgradeToPreferences(prefs)
            val mondayMinutes = clampMinutes(
                prefs[Keys.AVAILABLE_MONDAY] ?: WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES
            )
            prefs[Keys.AVAILABLE_MONDAY] = mondayMinutes
            prefs[Keys.AVAILABLE_TUESDAY] = mondayMinutes
            prefs[Keys.AVAILABLE_WEDNESDAY] = mondayMinutes
            prefs[Keys.AVAILABLE_THURSDAY] = mondayMinutes
            prefs[Keys.AVAILABLE_FRIDAY] = mondayMinutes
            prefs[Keys.AVAILABLE_MINUTES] = mondayMinutes
        }
    }

    suspend fun setAvailableMinutes(minutes: Int) {
        val currentDayOfWeek = clock.currentLogicalDate(getSnapshot().effectiveDayStartHour).dayOfWeek
        setAvailableMinutesForDay(currentDayOfWeek, minutes)
    }

    suspend fun setDayStartHour(hour: Int) {
        val clamped = TrueDayClock.clampDayStartHour(hour)
        dataStore.edit { prefs ->
            applyUpgradeToPreferences(prefs)
            prefs[Keys.DAY_START_HOUR] = clamped
        }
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

    suspend fun completeOnboarding(
        availableMinutes: Int?,
        todayDayOfWeek: DayOfWeek
    ) {
        dataStore.edit { prefs ->
            applyUpgradeToPreferences(prefs)
            if (availableMinutes != null) {
                val clamped = clampMinutes(availableMinutes)
                prefs[Keys.keyFor(todayDayOfWeek)] = clamped
                if (todayDayOfWeek == DayOfWeek.MONDAY) {
                    prefs[Keys.AVAILABLE_MINUTES] = clamped
                }
            }
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = true
        }
    }

    suspend fun markOnboardingCompleted() {
        dataStore.edit { prefs ->
            applyUpgradeToPreferences(prefs)
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = true
        }
    }

    suspend fun recordSymbolShortcutUse() {
        dataStore.edit { prefs ->
            val current = (prefs[Keys.SYMBOL_SHORTCUT_USE_COUNT] ?: 0).coerceAtLeast(0)
            prefs[Keys.SYMBOL_SHORTCUT_USE_COUNT] = (current + 1).coerceAtMost(100)
        }
    }

    suspend fun dismissQuickAddHint() {
        dataStore.edit { prefs ->
            prefs[Keys.QUICK_ADD_HINT_DISMISSED] = true
        }
    }

    suspend fun restoreSettings(settings: UserSettings) {
        val capacity = settings.effectiveWeekdayCapacity.clamped(
            CapacityCalculator.MIN_AVAILABLE_MINUTES,
            CapacityCalculator.MAX_AVAILABLE_MINUTES
        )
        dataStore.edit { prefs ->
            prefs[Keys.SETTINGS_VERSION] = CURRENT_SETTINGS_VERSION
            prefs[Keys.AVAILABLE_MINUTES] = capacity.monday
            prefs[Keys.AVAILABLE_MONDAY] = capacity.monday
            prefs[Keys.AVAILABLE_TUESDAY] = capacity.tuesday
            prefs[Keys.AVAILABLE_WEDNESDAY] = capacity.wednesday
            prefs[Keys.AVAILABLE_THURSDAY] = capacity.thursday
            prefs[Keys.AVAILABLE_FRIDAY] = capacity.friday
            prefs[Keys.AVAILABLE_SATURDAY] = capacity.saturday
            prefs[Keys.AVAILABLE_SUNDAY] = capacity.sunday
            prefs[Keys.REALITY_TAX_ENABLED] = settings.realityTaxEnabled
            prefs[Keys.ROUGH_DAY_MODE_ENABLED] = settings.roughDayModeEnabled
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = settings.biometricLockEnabled
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = true
            prefs[Keys.SYMBOL_SHORTCUT_USE_COUNT] = settings.symbolShortcutUseCount.coerceAtLeast(0)
            prefs[Keys.QUICK_ADD_HINT_DISMISSED] = settings.quickAddHintDismissed
            prefs[Keys.DAY_START_HOUR] = TrueDayClock.clampDayStartHour(settings.dayStartHour)
            if (!settings.appPinHash.isNullOrBlank() && !settings.appPinSalt.isNullOrBlank()) {
                prefs[Keys.APP_PIN_HASH] = settings.appPinHash
                prefs[Keys.APP_PIN_SALT] = settings.appPinSalt
            } else {
                prefs.remove(Keys.APP_PIN_HASH)
                prefs.remove(Keys.APP_PIN_SALT)
            }
        }
    }

    companion object {
        const val CURRENT_SETTINGS_VERSION = 4

        private fun clampMinutes(minutes: Int): Int = minutes.coerceIn(
            CapacityCalculator.MIN_AVAILABLE_MINUTES,
            CapacityCalculator.MAX_AVAILABLE_MINUTES
        )

        /**
         * Resolves a [WeekdayCapacity] from raw [Preferences] without losing existing user data:
         * - If per-weekday keys exist, reads each day (falling back to legacy or defaults).
         * - Else if the legacy single `available_minutes` key exists, copies it to all 7 days.
         * - Else returns the fresh defaults (6h Mon-Fri, 3h Sat-Sun).
         */
        fun resolveWeekdayCapacity(prefs: Preferences): WeekdayCapacity {
            val hasPerWeekdayKeys = Keys.ALL_WEEKDAY_KEYS.any { prefs[it] != null }
            val legacyMinutes = prefs[Keys.AVAILABLE_MINUTES]?.let(::clampMinutes)

            if (hasPerWeekdayKeys) {
                fun readDay(day: DayOfWeek, fallbackDefault: Int): Int {
                    val raw = prefs[Keys.keyFor(day)] ?: legacyMinutes ?: fallbackDefault
                    return clampMinutes(raw)
                }
                return WeekdayCapacity(
                    monday = readDay(DayOfWeek.MONDAY, WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES),
                    tuesday = readDay(DayOfWeek.TUESDAY, WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES),
                    wednesday = readDay(DayOfWeek.WEDNESDAY, WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES),
                    thursday = readDay(DayOfWeek.THURSDAY, WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES),
                    friday = readDay(DayOfWeek.FRIDAY, WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES),
                    saturday = readDay(DayOfWeek.SATURDAY, WeekdayCapacity.DEFAULT_WEEKEND_MINUTES),
                    sunday = readDay(DayOfWeek.SUNDAY, WeekdayCapacity.DEFAULT_WEEKEND_MINUTES)
                )
            }

            if (legacyMinutes != null) {
                return WeekdayCapacity.uniform(legacyMinutes)
            }

            return WeekdayCapacity.default()
        }

        fun fromPreferences(prefs: Preferences): UserSettings {
            val capacity = resolveWeekdayCapacity(prefs)
            return UserSettings(
                availableMinutes = capacity.monday,
                weekdayCapacity = capacity,
                realityTaxEnabled = prefs[Keys.REALITY_TAX_ENABLED] ?: true,
                roughDayModeEnabled = prefs[Keys.ROUGH_DAY_MODE_ENABLED] ?: false,
                themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                    runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
                } ?: ThemeMode.SYSTEM,
                biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
                appPinHash = prefs[Keys.APP_PIN_HASH],
                appPinSalt = prefs[Keys.APP_PIN_SALT],
                hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
                symbolShortcutUseCount = (prefs[Keys.SYMBOL_SHORTCUT_USE_COUNT] ?: 0).coerceAtLeast(0),
                quickAddHintDismissed = prefs[Keys.QUICK_ADD_HINT_DISMISSED] ?: false,
                dayStartHour = TrueDayClock.clampDayStartHour(
                    prefs[Keys.DAY_START_HOUR] ?: TrueDayClock.DEFAULT_DAY_START_HOUR
                )
            )
        }

        fun applyUpgradeToPreferences(prefs: MutablePreferences) {
            val currentVersion = prefs[Keys.SETTINGS_VERSION] ?: 1
            val missingAnyWeekdayKey = Keys.ALL_WEEKDAY_KEYS.any { prefs[it] == null }
            val missingOnboardingKey = prefs[Keys.HAS_COMPLETED_ONBOARDING] == null
            val missingDayStartKey = prefs[Keys.DAY_START_HOUR] == null
            if (currentVersion >= CURRENT_SETTINGS_VERSION &&
                !missingAnyWeekdayKey &&
                !missingOnboardingKey &&
                !missingDayStartKey
            ) {
                return
            }

            val hadExistingPreferences = prefs[Keys.SETTINGS_VERSION] != null ||
                prefs[Keys.AVAILABLE_MINUTES] != null ||
                Keys.ALL_WEEKDAY_KEYS.any { prefs[it] != null } ||
                prefs[Keys.REALITY_TAX_ENABLED] != null ||
                prefs[Keys.ROUGH_DAY_MODE_ENABLED] != null ||
                prefs[Keys.THEME_MODE] != null ||
                prefs[Keys.BIOMETRIC_LOCK_ENABLED] != null ||
                prefs[Keys.APP_PIN_HASH] != null ||
                prefs[Keys.SYMBOL_SHORTCUT_USE_COUNT] != null ||
                prefs[Keys.QUICK_ADD_HINT_DISMISSED] != null

            val resolved = resolveWeekdayCapacity(prefs)
            prefs[Keys.AVAILABLE_MONDAY] = resolved.monday
            prefs[Keys.AVAILABLE_TUESDAY] = resolved.tuesday
            prefs[Keys.AVAILABLE_WEDNESDAY] = resolved.wednesday
            prefs[Keys.AVAILABLE_THURSDAY] = resolved.thursday
            prefs[Keys.AVAILABLE_FRIDAY] = resolved.friday
            prefs[Keys.AVAILABLE_SATURDAY] = resolved.saturday
            prefs[Keys.AVAILABLE_SUNDAY] = resolved.sunday
            prefs[Keys.AVAILABLE_MINUTES] = resolved.monday

            if (missingOnboardingKey) {
                // Existing users upgrading from an earlier version never see first-launch onboarding
                prefs[Keys.HAS_COMPLETED_ONBOARDING] = hadExistingPreferences
            }

            if (missingDayStartKey) {
                prefs[Keys.DAY_START_HOUR] = TrueDayClock.DEFAULT_DAY_START_HOUR
            }

            prefs[Keys.SETTINGS_VERSION] = CURRENT_SETTINGS_VERSION
        }
    }
}
