package com.finanzasiglesia.data.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Preferencias locales: sesión activa, última actividad y UUID del dispositivo. */
@Singleton
class AppPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    val sessionUserId: Flow<String?> = dataStore.data.map { it[KEY_USER_ID] }
    val activeDepartmentIdFlow: Flow<String?> = dataStore.data.map { it[KEY_ACTIVE_DEPARTMENT_ID] }
    val deviceIdFlow: Flow<String?> = dataStore.data.map { it[KEY_DEVICE_ID] }
    val screenshotProtection: Flow<Boolean> = dataStore.data.map { it[KEY_SCREENSHOT_PROTECTION] ?: false }

    suspend fun setScreenshotProtection(enabled: Boolean) {
        dataStore.edit { it[KEY_SCREENSHOT_PROTECTION] = enabled }
    }

    suspend fun getSessionUserId(): String? = dataStore.data.first()[KEY_USER_ID]

    suspend fun getActiveDepartmentId(): String? = dataStore.data.first()[KEY_ACTIVE_DEPARTMENT_ID]

    suspend fun setActiveDepartmentId(departmentId: String?) {
        dataStore.edit {
            if (departmentId.isNullOrBlank()) it.remove(KEY_ACTIVE_DEPARTMENT_ID)
            else it[KEY_ACTIVE_DEPARTMENT_ID] = departmentId
        }
    }

    suspend fun setSession(userId: String, now: Long) {
        dataStore.edit {
            it[KEY_USER_ID] = userId
            it[KEY_LAST_ACTIVITY] = now
            it.remove(KEY_ACTIVE_DEPARTMENT_ID)
        }
    }

    suspend fun clearSession() {
        dataStore.edit {
            it.remove(KEY_USER_ID)
            it.remove(KEY_LAST_ACTIVITY)
            it.remove(KEY_ACTIVE_DEPARTMENT_ID)
        }
    }

    suspend fun getLastActivity(): Long = dataStore.data.first()[KEY_LAST_ACTIVITY] ?: 0L

    suspend fun setLastActivity(now: Long) {
        dataStore.edit {
            if (it[KEY_USER_ID] != null) it[KEY_LAST_ACTIVITY] = now
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = dataStore.data.first()[KEY_DEVICE_ID]
        if (existing != null) return existing
        val generated = UUID.randomUUID().toString()
        var result = generated
        dataStore.edit {
            val current = it[KEY_DEVICE_ID]
            if (current == null) {
                it[KEY_DEVICE_ID] = generated
                result = generated
            } else {
                result = current
            }
        }
        return result
    }

    companion object {
        private val KEY_USER_ID = stringPreferencesKey("session_user_id")
        private val KEY_ACTIVE_DEPARTMENT_ID = stringPreferencesKey("session_active_department_id")
        private val KEY_LAST_ACTIVITY = longPreferencesKey("session_last_activity")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
    }
}
