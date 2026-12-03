package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "watchlist_items")
data class WatchlistItem(
  @PrimaryKey val url: String,
  val title: String,
  val domainHost: String,
  val savedAt: Long = System.currentTimeMillis(),
)

@Dao
interface WatchlistDao {
  @Query("SELECT * FROM watchlist_items ORDER BY savedAt DESC")
  fun observeAll(): Flow<List<WatchlistItem>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: WatchlistItem)

  @Query("DELETE FROM watchlist_items WHERE url = :url")
  suspend fun deleteByUrl(url: String)
}

@Database(entities = [WatchlistItem::class], version = 1, exportSchema = false)
abstract class WatchlistDatabase : RoomDatabase() {
  abstract fun watchlistDao(): WatchlistDao

  companion object {
    @Volatile private var instance: WatchlistDatabase? = null

    fun getInstance(context: Context): WatchlistDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                WatchlistDatabase::class.java,
                "dramastream_watchlist.db",
              )
              .build()
              .also { instance = it }
        }
  }
}

class WatchlistRepository(private val dao: WatchlistDao) {
  val watchlistItems: Flow<List<WatchlistItem>> = dao.observeAll()

  suspend fun save(item: WatchlistItem) {
    dao.upsert(item)
  }

  suspend fun remove(url: String) {
    dao.deleteByUrl(url)
  }
}
