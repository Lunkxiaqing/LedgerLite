package com.ledgerlite.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.ledgerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ledgerlite_preferences",
)

data class LedgerPreferences(
    val onboardingCompleted: Boolean = false,
    val lastCategoryId: Long? = null,
    val lastUsedItemByCategory: Map<Long, Long> = emptyMap(),
    /**
     * Whether the foreground guard may keep the notification listener bound. It only
     * takes effect while the system's notification access is granted as well.
     */
    val listenerGuardEnabled: Boolean = true,
)

/**
 * First-launch acknowledgement, the last-used category/item and the user's
 * keep-alive choice live here. Money and notification contents live in Room only.
 */
class PreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.ledgerDataStore

    val preferences: Flow<LedgerPreferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            val lastItems = buildMap {
                prefs.asMap().forEach { (key, value) ->
                    val name = key.name
                    if (name.startsWith(LAST_ITEM_PREFIX) && value is Long) {
                        val categoryId = name.removePrefix(LAST_ITEM_PREFIX).toLongOrNull()
                        if (categoryId != null) put(categoryId, value)
                    }
                }
            }
            LedgerPreferences(
                onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
                lastCategoryId = prefs[KEY_LAST_CATEGORY],
                lastUsedItemByCategory = lastItems,
                listenerGuardEnabled = prefs[KEY_LISTENER_GUARD_ENABLED] ?: true,
            )
        }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setListenerGuardEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_LISTENER_GUARD_ENABLED] = enabled }
    }

    suspend fun setLastCategoryId(categoryId: Long?) {
        dataStore.edit { prefs ->
            if (categoryId == null) prefs.remove(KEY_LAST_CATEGORY)
            else prefs[KEY_LAST_CATEGORY] = categoryId
        }
    }

    suspend fun setLastUsedItem(categoryId: Long, itemId: Long) {
        dataStore.edit { it[lastItemKey(categoryId)] = itemId }
    }

    private fun lastItemKey(categoryId: Long) = longPreferencesKey("$LAST_ITEM_PREFIX$categoryId")

    companion object {
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_LAST_CATEGORY = longPreferencesKey("last_category_id")
        private const val LAST_ITEM_PREFIX = "last_item_"
        // Absent on installs made before 1.1.0; those default to guard enabled.
        private val KEY_LISTENER_GUARD_ENABLED = booleanPreferencesKey("listener_guard_enabled")
    }
}
