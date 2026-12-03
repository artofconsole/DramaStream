package com.example

import android.app.Application
import com.example.data.SettingsRepository
import com.example.data.local.WatchlistDatabase
import com.example.data.local.WatchlistRepository

class DramaStreamApplication : Application() {
  lateinit var settingsRepository: SettingsRepository
    private set

  lateinit var watchlistRepository: WatchlistRepository
    private set

  override fun onCreate() {
    super.onCreate()
    settingsRepository = SettingsRepository(this)
    val db = WatchlistDatabase.getInstance(this)
    watchlistRepository = WatchlistRepository(db.watchlistDao())
  }
}
