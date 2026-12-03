package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dramaDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "dramastream_prefs")

data class AppSettings(
  val baseDomain: String = DomainConfig.DEFAULT_BASE_DOMAIN,
  val shieldEnabled: Boolean = true,
  val cosmeticHideEnabled: Boolean = true,
  val autoLandscapeFullscreen: Boolean = true,
  val autoOpenVerticalReel: Boolean = true,
  val totalBlockedCount: Long = 0L,
  val recentSearches: List<String> = emptyList(),
)

class SettingsRepository(private val context: Context) {

  private object Keys {
    val BASE_DOMAIN = stringPreferencesKey("base_domain")
    val SHIELD_ENABLED = booleanPreferencesKey("shield_enabled")
    val COSMETIC_HIDE_ENABLED = booleanPreferencesKey("cosmetic_hide_enabled")
    val AUTO_LANDSCAPE_FULLSCREEN = booleanPreferencesKey("auto_landscape_fullscreen")
    val AUTO_OPEN_VERTICAL_REEL = booleanPreferencesKey("auto_open_vertical_reel")
    val TOTAL_BLOCKED_COUNT = longPreferencesKey("total_blocked_count")
    val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
  }

  val settingsFlow: Flow<AppSettings> =
    context.dramaDataStore.data.map { prefs ->
      val savedDomain = prefs[Keys.BASE_DOMAIN] ?: DomainConfig.DEFAULT_BASE_DOMAIN
      val normalizedDomain =
        DomainConfig.normalizeInput(savedDomain).ifBlank { DomainConfig.DEFAULT_BASE_DOMAIN }
      val searchesRaw = prefs[Keys.RECENT_SEARCHES].orEmpty()
      val recentSearches =
        if (searchesRaw.isBlank()) {
          emptyList()
        } else {
          searchesRaw.split(SEARCH_DELIMITER).filter { it.isNotBlank() }
        }
      AppSettings(
        baseDomain = normalizedDomain,
        shieldEnabled = prefs[Keys.SHIELD_ENABLED] ?: true,
        cosmeticHideEnabled = prefs[Keys.COSMETIC_HIDE_ENABLED] ?: true,
        autoLandscapeFullscreen = prefs[Keys.AUTO_LANDSCAPE_FULLSCREEN] ?: true,
        autoOpenVerticalReel = prefs[Keys.AUTO_OPEN_VERTICAL_REEL] ?: true,
        totalBlockedCount = prefs[Keys.TOTAL_BLOCKED_COUNT] ?: 0L,
        recentSearches = recentSearches,
      )
    }

  suspend fun saveBaseDomain(normalizedDomain: String) {
    context.dramaDataStore.edit { prefs -> prefs[Keys.BASE_DOMAIN] = normalizedDomain }
  }

  suspend fun resetBaseDomain() {
    context.dramaDataStore.edit { prefs ->
      prefs[Keys.BASE_DOMAIN] = DomainConfig.DEFAULT_BASE_DOMAIN
    }
  }

  suspend fun setShieldEnabled(enabled: Boolean) {
    context.dramaDataStore.edit { prefs -> prefs[Keys.SHIELD_ENABLED] = enabled }
  }

  suspend fun setCosmeticHideEnabled(enabled: Boolean) {
    context.dramaDataStore.edit { prefs -> prefs[Keys.COSMETIC_HIDE_ENABLED] = enabled }
  }

  suspend fun setAutoLandscapeFullscreen(enabled: Boolean) {
    context.dramaDataStore.edit { prefs -> prefs[Keys.AUTO_LANDSCAPE_FULLSCREEN] = enabled }
  }

  suspend fun setAutoOpenVerticalReel(enabled: Boolean) {
    context.dramaDataStore.edit { prefs -> prefs[Keys.AUTO_OPEN_VERTICAL_REEL] = enabled }
  }

  suspend fun incrementBlockedCount() {
    context.dramaDataStore.edit { prefs ->
      val current = prefs[Keys.TOTAL_BLOCKED_COUNT] ?: 0L
      prefs[Keys.TOTAL_BLOCKED_COUNT] = current + 1L
    }
  }

  suspend fun addRecentSearch(query: String) {
    val clean = query.trim().replace(SEARCH_DELIMITER, " ")
    if (clean.isEmpty()) return
    context.dramaDataStore.edit { prefs ->
      val existing =
        prefs[Keys.RECENT_SEARCHES]
          ?.split(SEARCH_DELIMITER)
          ?.filter { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
          .orEmpty()
      val updated = (listOf(clean) + existing).take(MAX_RECENT_SEARCHES)
      prefs[Keys.RECENT_SEARCHES] = updated.joinToString(SEARCH_DELIMITER)
    }
  }

  suspend fun clearRecentSearches() {
    context.dramaDataStore.edit { prefs -> prefs.remove(Keys.RECENT_SEARCHES) }
  }

  private companion object {
    const val SEARCH_DELIMITER = "\u001F"
    const val MAX_RECENT_SEARCHES = 10
  }
}
