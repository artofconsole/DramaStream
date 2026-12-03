package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettings
import com.example.data.DomainConfig
import com.example.data.DomainErrorReason
import com.example.data.DomainValidationResult
import com.example.data.SettingsRepository
import com.example.data.local.WatchlistItem
import com.example.data.local.WatchlistRepository
import kotlinx.coroutines.channels.Channel
import org.json.JSONObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
  BROWSE,
  SEARCH,
  WATCHLIST,
  SETTINGS,
}

data class BlockedEvent(
  val id: Long,
  val host: String,
  val reason: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

sealed interface WebCommand {
  data class LoadUrl(val url: String) : WebCommand

  data class SearchOnSite(val query: String) : WebCommand

  data object ExtractAndOpenVerticalReel : WebCommand

  data object Reload : WebCommand

  data object StopLoading : WebCommand

  data object GoBack : WebCommand

  data object GoForward : WebCommand

  data object ClearWebCache : WebCommand
}

data class EpisodeEntry(
  val url: String,
  val title: String,
  val streamUrl: String? = null,
)

data class SniffedStreamInfo(
  val streamUrl: String,
  val referer: String? = null,
  val origin: String? = null,
)

data class VerticalReelState(
  val isActive: Boolean = false,
  val seriesTitle: String = "",
  val episodes: List<EpisodeEntry> = emptyList(),
  val initialPageIndex: Int = 0,
  val autoNextEnabled: Boolean = true,
)

sealed interface UiEvent {
  data class ShowSnackbar(val message: String) : UiEvent
}

data class DramaUiState(
  val activeTab: AppTab = AppTab.BROWSE,
  val settings: AppSettings = AppSettings(),
  val watchlist: List<WatchlistItem> = emptyList(),
  val currentUrl: String = DomainConfig.buildHomeUrl(DomainConfig.DEFAULT_BASE_DOMAIN),
  val currentTitle: String = "",
  val loadProgress: Int = 0,
  val isLoading: Boolean = false,
  val canGoBack: Boolean = false,
  val canGoForward: Boolean = false,
  val pageLoadError: String? = null,
  val sessionBlockedCount: Int = 0,
  val blockedEvents: List<BlockedEvent> = emptyList(),
  val isShieldSheetVisible: Boolean = false,
  val isFullscreenVideo: Boolean = false,
  val verticalReel: VerticalReelState = VerticalReelState(),
  val sniffedStreams: Map<String, String> = emptyMap(),
  val streamHeaders: Map<String, SniffedStreamInfo> = emptyMap(),
) {
  val isCurrentPageBookmarked: Boolean
    get() = watchlist.any { it.url == currentUrl }
}

class DramaViewModel(
  private val settingsRepository: SettingsRepository,
  private val watchlistRepository: WatchlistRepository,
) : ViewModel() {

  private val activeTab = MutableStateFlow(AppTab.BROWSE)
  private val webState = MutableStateFlow(WebBrowserRuntimeState())
  private val blockedEvents = MutableStateFlow<List<BlockedEvent>>(emptyList())
  private val sessionBlockedCount = MutableStateFlow(0)
  private val isShieldSheetVisible = MutableStateFlow(false)
  private val isFullscreenVideo = MutableStateFlow(false)
  private val verticalReelState = MutableStateFlow(VerticalReelState())
  private val sniffedStreams = MutableStateFlow<Map<String, String>>(emptyMap())
  private val streamHeaders = MutableStateFlow<Map<String, SniffedStreamInfo>>(emptyMap())
  private var autoOpenedForPageKey: String? = null
  private var lastDismissedPageKey: String? = null
  private var lastDismissedStreamUrl: String? = null
  private var verticalEntryPageKey: String = ""
  private var lastBrowseTapMs: Long = 0L
  private var nextEventId = 1L

  private val _webCommands = Channel<WebCommand>(Channel.BUFFERED)
  val webCommands: Flow<WebCommand> = _webCommands.receiveAsFlow()

  private val _uiEvents = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
  val uiEvents: SharedFlow<UiEvent> = _uiEvents.asSharedFlow()

  init {
    viewModelScope.launch {
      val initialSettings = settingsRepository.settingsFlow.first()
      val homeUrl = DomainConfig.buildHomeUrl(initialSettings.baseDomain)
      webState.update { it.copy(currentUrl = homeUrl) }
      _webCommands.send(WebCommand.LoadUrl(homeUrl))
    }
  }

  val uiState: StateFlow<DramaUiState> =
    combine(
        activeTab,
        settingsRepository.settingsFlow,
        watchlistRepository.watchlistItems,
        webState,
        combine(
          blockedEvents,
          sessionBlockedCount,
          isShieldSheetVisible,
          isFullscreenVideo,
          combine(verticalReelState, sniffedStreams, streamHeaders) { reel, streams, headers ->
            Triple(reel, streams, headers)
          },
        ) { events, count, sheetVisible, fullscreen, reelTriple ->
          ShieldOverlayState(
            events,
            count,
            sheetVisible,
            fullscreen,
            reelTriple.first,
            reelTriple.second,
            reelTriple.third,
          )
        },
      ) { tab, settings, watchlist, browser, shield ->
        DramaUiState(
          activeTab = tab,
          settings = settings,
          watchlist = watchlist,
          currentUrl = browser.currentUrl.ifBlank { DomainConfig.buildHomeUrl(settings.baseDomain) },
          currentTitle = browser.currentTitle,
          loadProgress = browser.loadProgress,
          isLoading = browser.isLoading,
          canGoBack = browser.canGoBack,
          canGoForward = browser.canGoForward,
          pageLoadError = browser.pageLoadError,
          sessionBlockedCount = shield.sessionBlockedCount,
          blockedEvents = shield.blockedEvents,
          isShieldSheetVisible = shield.isShieldSheetVisible,
          isFullscreenVideo = shield.isFullscreenVideo,
          verticalReel = shield.verticalReel,
          sniffedStreams = shield.sniffedStreams,
          streamHeaders = shield.streamHeaders,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DramaUiState(),
      )

  fun selectTab(tab: AppTab) {
    if (tab != AppTab.BROWSE) lastBrowseTapMs = 0L
    activeTab.value = tab
  }

  fun onNavigationTabClick(tab: AppTab, nowMs: Long = System.currentTimeMillis()) {
    if (tab != AppTab.BROWSE) {
      lastBrowseTapMs = 0L
      activeTab.value = tab
      return
    }
    if (lastBrowseTapMs > 0L && (nowMs - lastBrowseTapMs) in 0L..DOUBLE_TAP_HOME_WINDOW_MS) {
      lastBrowseTapMs = 0L
      goHome()
    } else {
      lastBrowseTapMs = nowMs
      activeTab.value = AppTab.BROWSE
    }
  }

  fun openUrlInBrowse(url: String) {
    autoOpenedForPageKey = null
    lastDismissedPageKey = null
    lastDismissedStreamUrl = null
    activeTab.value = AppTab.BROWSE
    webState.update { it.copy(pageLoadError = null) }
    _webCommands.trySend(WebCommand.LoadUrl(url))
  }

  fun goHome() {
    val homeUrl = DomainConfig.buildHomeUrl(uiState.value.settings.baseDomain)
    openUrlInBrowse(homeUrl)
  }

  fun reloadOrStop() {
    if (uiState.value.isLoading) {
      _webCommands.trySend(WebCommand.StopLoading)
    } else {
      webState.update { it.copy(pageLoadError = null) }
      _webCommands.trySend(WebCommand.Reload)
    }
  }

  fun goBackInBrowser() {
    _webCommands.trySend(WebCommand.GoBack)
  }

  fun goForwardInBrowser() {
    _webCommands.trySend(WebCommand.GoForward)
  }

  fun submitSearch(query: String) {
    val clean = query.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch { settingsRepository.addRecentSearch(clean) }
    activeTab.value = AppTab.BROWSE
    webState.update { it.copy(pageLoadError = null) }
    _webCommands.trySend(WebCommand.SearchOnSite(clean))
  }

  fun openQuickPath(path: String) {
    val url = DomainConfig.buildPathUrl(uiState.value.settings.baseDomain, path)
    openUrlInBrowse(url)
  }

  fun clearRecentSearches() {
    viewModelScope.launch { settingsRepository.clearRecentSearches() }
  }

  fun toggleCurrentBookmark(liveUrl: String? = null, liveTitle: String? = null) {
    val current = uiState.value
    val url = liveUrl?.takeIf { it.isNotBlank() } ?: current.currentUrl
    if (url.isBlank()) return
    viewModelScope.launch {
      val alreadySaved = current.watchlist.any { it.url == url }
      if (alreadySaved) {
        watchlistRepository.remove(url)
        _uiEvents.emit(UiEvent.ShowSnackbar("Kayıtlılardan kaldırıldı"))
      } else {
        val host = DomainConfig.extractHost(url) ?: "dramadizilerim1.com"
        val title =
          liveTitle
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: current.currentTitle
              .trim()
              .ifBlank { url.removePrefix("https://").removePrefix("http://") }
        watchlistRepository.save(
          WatchlistItem(url = url, title = title, domainHost = host)
        )
        _uiEvents.emit(UiEvent.ShowSnackbar("Kayıtlılara eklendi"))
      }
    }
  }

  fun removeWatchlistItem(url: String) {
    viewModelScope.launch {
      watchlistRepository.remove(url)
      _uiEvents.emit(UiEvent.ShowSnackbar("Kayıtlılardan kaldırıldı"))
    }
  }

  fun saveBaseDomain(rawInput: String): DomainValidationResult {
    val result = DomainConfig.validate(rawInput)
    if (result is DomainValidationResult.Valid) {
      viewModelScope.launch {
        settingsRepository.saveBaseDomain(result.normalizedUrl)
        val homeUrl = DomainConfig.buildHomeUrl(result.normalizedUrl)
        activeTab.value = AppTab.BROWSE
        webState.update { it.copy(pageLoadError = null, currentUrl = homeUrl) }
        _webCommands.send(WebCommand.LoadUrl(homeUrl))
        _uiEvents.emit(UiEvent.ShowSnackbar("Site adresi ${result.normalizedUrl} olarak güncellendi"))
      }
    }
    return result
  }

  fun resetBaseDomain() {
    viewModelScope.launch {
      settingsRepository.resetBaseDomain()
      val homeUrl = DomainConfig.buildHomeUrl(DomainConfig.DEFAULT_BASE_DOMAIN)
      activeTab.value = AppTab.BROWSE
      webState.update { it.copy(pageLoadError = null, currentUrl = homeUrl) }
      _webCommands.send(WebCommand.LoadUrl(homeUrl))
      _uiEvents.emit(
        UiEvent.ShowSnackbar("Varsayılan alan adına sıfırlandı: ${DomainConfig.DEFAULT_BASE_DOMAIN}")
      )
    }
  }

  fun setShieldEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepository.setShieldEnabled(enabled)
      _webCommands.send(WebCommand.Reload)
    }
  }

  fun setCosmeticHideEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepository.setCosmeticHideEnabled(enabled)
      _webCommands.send(WebCommand.Reload)
    }
  }

  fun setAutoLandscapeFullscreen(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setAutoLandscapeFullscreen(enabled) }
  }

  fun setAutoOpenVerticalReel(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setAutoOpenVerticalReel(enabled) }
  }

  fun clearBrowserCache() {
    viewModelScope.launch {
      _webCommands.send(WebCommand.ClearWebCache)
      _uiEvents.emit(UiEvent.ShowSnackbar("Web önbelleği ve çerezler temizlendi."))
    }
  }

  fun setShieldSheetVisible(visible: Boolean) {
    isShieldSheetVisible.value = visible
  }

  fun clearBlockedEventsLog() {
    blockedEvents.value = emptyList()
  }

  fun onPageStarted(url: String, canGoBack: Boolean, canGoForward: Boolean) {
    resetAutoOpenIfNavigatedAway(url)
    webState.update {
      it.copy(
        currentUrl = url,
        isLoading = true,
        loadProgress = 10,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        pageLoadError = null,
      )
    }
  }

  fun onUrlVisited(url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) {
    resetAutoOpenIfNavigatedAway(url)
    webState.update {
      it.copy(
        currentUrl = url,
        currentTitle = title?.takeIf { t -> t.isNotBlank() } ?: it.currentTitle,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
      )
    }
  }

  fun onPageFinished(url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) {
    webState.update {
      it.copy(
        currentUrl = url,
        currentTitle = title?.takeIf { t -> t.isNotBlank() } ?: it.currentTitle,
        isLoading = false,
        loadProgress = 100,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
      )
    }
  }

  fun onProgressChanged(progress: Int, canGoBack: Boolean, canGoForward: Boolean) {
    webState.update {
      it.copy(
        loadProgress = progress,
        isLoading = progress in 1..99,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
      )
    }
  }

  fun onTitleChanged(title: String?) {
    if (!title.isNullOrBlank()) {
      webState.update { it.copy(currentTitle = title) }
    }
  }

  fun onPageLoadError(description: String) {
    webState.update { it.copy(isLoading = false, pageLoadError = description) }
  }

  fun onBlockedEvent(reason: String, host: String) {
    sessionBlockedCount.update { it + 1 }
    val event = BlockedEvent(id = nextEventId++, host = host, reason = reason)
    blockedEvents.update { existing -> (listOf(event) + existing).take(40) }
    viewModelScope.launch { settingsRepository.incrementBlockedCount() }
  }

  fun setFullscreenVideo(active: Boolean) {
    isFullscreenVideo.value = active
  }

  fun requestVerticalReelMode() {
    _webCommands.trySend(WebCommand.ExtractAndOpenVerticalReel)
  }

  fun openVerticalReelFromJson(jsonPayload: String?, fallbackUrl: String, fallbackTitle: String) {
    val cleanFallbackUrl = fallbackUrl.ifBlank { uiState.value.currentUrl }
    val cleanFallbackTitle =
      fallbackTitle.trim().ifBlank { uiState.value.currentTitle.ifBlank { "Bölüm" } }

    var seriesTitle = cleanFallbackTitle
    var currentPageUrl = cleanFallbackUrl
    var directVideoUrl = ""
    val episodes = mutableListOf<EpisodeEntry>()

    if (!jsonPayload.isNullOrBlank()) {
      try {
        val obj = JSONObject(jsonPayload)
        seriesTitle = obj.optString("seriesTitle", cleanFallbackTitle).ifBlank { cleanFallbackTitle }
        currentPageUrl = obj.optString("currentUrl", cleanFallbackUrl).ifBlank { cleanFallbackUrl }
        directVideoUrl = obj.optString("directVideoUrl", "")
        val arr = obj.optJSONArray("episodes")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val epUrl = item.optString("url").trim()
            val epTitle = item.optString("title").trim().ifBlank { "Bölüm ${i + 1}" }
            if (epUrl.isNotEmpty()) {
              val normalizedKey = normalizePageKey(epUrl)
              val knownStream =
                if (normalizePageKey(currentPageUrl) == normalizedKey && directVideoUrl.isNotBlank()) {
                  directVideoUrl
                } else {
                  sniffedStreams.value[normalizedKey]
                }
              episodes.add(EpisodeEntry(url = epUrl, title = epTitle, streamUrl = knownStream))
            }
          }
        }
      } catch (_: Exception) {}
    }

    if (episodes.isEmpty()) {
      val key = normalizePageKey(currentPageUrl)
      val knownStream = directVideoUrl.ifBlank { sniffedStreams.value[key].orEmpty() }.ifBlank { null }
      episodes.add(EpisodeEntry(url = currentPageUrl, title = seriesTitle, streamUrl = knownStream))
    }

    if (directVideoUrl.isNotBlank()) {
      onStreamSniffed(currentPageUrl, directVideoUrl)
    }

    val targetKey = normalizePageKey(currentPageUrl)
    verticalEntryPageKey = targetKey
    val initialIndex =
      episodes.indexOfFirst { normalizePageKey(it.url) == targetKey }.takeIf { it >= 0 } ?: 0

    verticalReelState.value =
      VerticalReelState(
        isActive = true,
        seriesTitle = seriesTitle,
        episodes = episodes,
        initialPageIndex = initialIndex,
        autoNextEnabled = verticalReelState.value.autoNextEnabled,
      )
  }

  fun closeVerticalReel() {
    val entryKey = verticalEntryPageKey.ifBlank { normalizePageKey(uiState.value.currentUrl) }
    lastDismissedPageKey = entryKey.ifBlank { null }
    lastDismissedStreamUrl = sniffedStreams.value[entryKey]
    autoOpenedForPageKey = entryKey.ifBlank { null }
    verticalReelState.update { it.copy(isActive = false) }
  }

  fun toggleVerticalAutoNext() {
    verticalReelState.update { it.copy(autoNextEnabled = !it.autoNextEnabled) }
  }

  fun onVerticalPageChanged(index: Int) {
    // VerticalReelScreen manages activeEpisode display & bookmarking directly from reelState.episodes;
    // keep BrowseScreen's webState synced to the actual underlying WebView URL.
    if (index < 0 || index >= verticalReelState.value.episodes.size) return
  }

  fun onEpisodePlayerDetected(pageUrl: String?) {
    val cleanUrl = pageUrl?.takeIf { it.isNotBlank() } ?: return
    val state = uiState.value
    if (!state.settings.autoOpenVerticalReel || state.verticalReel.isActive || state.activeTab != AppTab.BROWSE) {
      return
    }
    if (!com.example.webview.AdShieldEngine.isCandidateEpisodeUrl(cleanUrl, state.settings.baseDomain)) {
      return
    }
    val key = normalizePageKey(cleanUrl)
    if (key.isBlank() || key == autoOpenedForPageKey || key == lastDismissedPageKey) return
    autoOpenedForPageKey = key
    _webCommands.trySend(WebCommand.ExtractAndOpenVerticalReel)
  }

  fun onStreamSniffed(
    pageUrl: String?,
    streamUrl: String,
    referer: String? = null,
    origin: String? = null,
  ) {
    val resolvedPage = pageUrl?.takeIf { it.isNotBlank() } ?: uiState.value.currentUrl
    val key = normalizePageKey(resolvedPage)
    if (key.isBlank() || streamUrl.isBlank()) return
    val lowerStream = streamUrl.lowercase()
    if (
      lowerStream.contains("subtitle") ||
        lowerStream.contains("caption") ||
        lowerStream.contains("sprite") ||
        lowerStream.contains("thumb")
    ) {
      return
    }
    if (!referer.isNullOrBlank() || !origin.isNullOrBlank()) {
      streamHeaders.update { existing ->
        val prev = existing[streamUrl]
        existing +
          (streamUrl to
            SniffedStreamInfo(
              streamUrl = streamUrl,
              referer = referer ?: prev?.referer,
              origin = origin ?: prev?.origin,
            ))
      }
    }
    val prevStream = sniffedStreams.value[key]
    val shouldUpdateSelectedStream =
      prevStream == null || streamPriority(streamUrl) > streamPriority(prevStream)
    if (shouldUpdateSelectedStream) {
      sniffedStreams.update { existing ->
        if (existing[key] == streamUrl) existing else existing + (key to streamUrl)
      }
      verticalReelState.update { reel ->
        if (!reel.isActive) reel
        else {
          val updated =
            reel.episodes.map { ep ->
              if (normalizePageKey(ep.url) == key) ep.copy(streamUrl = streamUrl) else ep
            }
          reel.copy(episodes = updated)
        }
      }
    }
    if (
      !uiState.value.verticalReel.isActive &&
        uiState.value.activeTab == AppTab.BROWSE &&
        prevStream != streamUrl &&
        streamUrl != lastDismissedStreamUrl &&
        key == lastDismissedPageKey
    ) {
      lastDismissedPageKey = null
      autoOpenedForPageKey = null
    }
    onEpisodePlayerDetected(resolvedPage)
  }

  private fun streamPriority(url: String): Int {
    val l = url.lowercase()
    return when {
      l.contains("master.m3u8") || l.contains("playlist.m3u8") -> 5
      l.contains(".m3u8") && !l.contains("chunk") && !l.contains("audio") -> 4
      l.contains(".m3u8") || l.contains("mpegurl") -> 3
      l.contains(".mp4") || l.contains(".webm") || l.contains(".m4v") -> 2
      else -> 1
    }
  }

  private fun resetAutoOpenIfNavigatedAway(url: String) {
    val key = normalizePageKey(url)
    if (key.isNotBlank() && key != autoOpenedForPageKey && key != lastDismissedPageKey) {
      autoOpenedForPageKey = null
      lastDismissedPageKey = null
      lastDismissedStreamUrl = null
    }
  }

  private fun normalizePageKey(url: String): String =
    url.trim().substringBefore('#').trimEnd('/')

  private data class WebBrowserRuntimeState(
    val currentUrl: String = "",
    val currentTitle: String = "",
    val loadProgress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val pageLoadError: String? = null,
  )

  private data class ShieldOverlayState(
    val blockedEvents: List<BlockedEvent>,
    val sessionBlockedCount: Int,
    val isShieldSheetVisible: Boolean,
    val isFullscreenVideo: Boolean,
    val verticalReel: VerticalReelState,
    val sniffedStreams: Map<String, String>,
    val streamHeaders: Map<String, SniffedStreamInfo>,
  )

  companion object {
    const val DOUBLE_TAP_HOME_WINDOW_MS = 600L

    fun factory(
      settingsRepository: SettingsRepository,
      watchlistRepository: WatchlistRepository,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return DramaViewModel(settingsRepository, watchlistRepository) as T
        }
      }
  }
}

fun formatDomainError(reason: DomainErrorReason): String =
  when (reason) {
    DomainErrorReason.EMPTY -> "Lütfen bir web sitesi alan adı veya URL girin."
    DomainErrorReason.INVALID_FORMAT ->
      "Geçerli bir http/https alan adı girin (ör. dramadizilerim1.com)."
  }
