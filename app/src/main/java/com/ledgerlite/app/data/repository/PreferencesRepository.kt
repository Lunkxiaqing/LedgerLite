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
)

/**
 * Only small UI conveniences are stored here: first-launch acknowledgement and the
 * last-used category/item. Money and notification contents live in Room only.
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
            )
        }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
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
    }
}
