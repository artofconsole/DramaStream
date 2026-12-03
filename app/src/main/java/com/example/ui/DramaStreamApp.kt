package com.example.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.screens.BrowseScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShieldLogSheet
import com.example.ui.screens.VerticalReelScreen
import com.example.ui.screens.WatchlistScreen

private data class NavDestination(
  val tab: AppTab,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val NAV_DESTINATIONS =
  listOf(
    NavDestination(
      tab = AppTab.BROWSE,
      labelRes = R.string.nav_browse,
      selectedIcon = Icons.Filled.Explore,
      unselectedIcon = Icons.Outlined.Explore,
      testTag = "nav_tab_browse",
    ),
    NavDestination(
      tab = AppTab.SEARCH,
      labelRes = R.string.nav_search,
      selectedIcon = Icons.Filled.Search,
      unselectedIcon = Icons.Outlined.Search,
      testTag = "nav_tab_search",
    ),
    NavDestination(
      tab = AppTab.WATCHLIST,
      labelRes = R.string.nav_watchlist,
      selectedIcon = Icons.Filled.Bookmark,
      unselectedIcon = Icons.Outlined.BookmarkBorder,
      testTag = "nav_tab_watchlist",
    ),
    NavDestination(
      tab = AppTab.SETTINGS,
      labelRes = R.string.nav_settings,
      selectedIcon = Icons.Filled.Settings,
      unselectedIcon = Icons.Outlined.Settings,
      testTag = "nav_tab_settings",
    ),
  )

@Composable
fun DramaStreamApp(viewModel: DramaViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val activity = context as? Activity

  var fullscreenView by remember { mutableStateOf<View?>(null) }
  var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  LaunchedEffect(viewModel.uiEvents) {
    viewModel.uiEvents.collect { event ->
      when (event) {
        is UiEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
      }
    }
  }

  val exitFullscreenAction: () -> Unit = {
    fullscreenCallback?.onCustomViewHidden()
    fullscreenCallback = null
    fullscreenView = null
    viewModel.setFullscreenVideo(false)
  }

  DisposableEffect(fullscreenView, uiState.settings.autoLandscapeFullscreen) {
    val window = activity?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, window.decorView)
      if (fullscreenView != null) {
        controller.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation =
          if (uiState.settings.autoLandscapeFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
          } else {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
          }
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
    onDispose {}
  }

  // Handle Back button cleanly for fullscreen video and WebView navigation history.
  BackHandler(enabled = fullscreenView != null) { exitFullscreenAction() }
  BackHandler(
    enabled =
      fullscreenView == null &&
        !uiState.verticalReel.isActive &&
        uiState.activeTab == AppTab.BROWSE &&
        uiState.canGoBack
  ) {
    viewModel.goBackInBrowser()
  }

  Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavigationRail = maxWidth >= 600.dp

      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (!useNavigationRail && fullscreenView == null) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface,
              windowInsets = WindowInsets.navigationBars,
            ) {
              NAV_DESTINATIONS.forEach { dest ->
                val selected = uiState.activeTab == dest.tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { viewModel.onNavigationTabClick(dest.tab) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = stringResource(dest.labelRes),
                    )
                  },
                  label = {
                    Text(
                      text = stringResource(dest.labelRes),
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.onSurface,
                      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (useNavigationRail && fullscreenView == null) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.fillMaxHeight(),
            ) {
              Spacer(modifier = Modifier.width(4.dp))
              NAV_DESTINATIONS.forEach { dest ->
                val selected = uiState.activeTab == dest.tab
                NavigationRailItem(
                  selected = selected,
                  onClick = { viewModel.onNavigationTabClick(dest.tab) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = stringResource(dest.labelRes),
                    )
                  },
                  label = {
                    Text(
                      text = stringResource(dest.labelRes),
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  colors =
                    NavigationRailItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.onSurface,
                      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // Keep BrowseScreen mounted so video playback and page state survive tab switches.
            BrowseScreen(
              uiState = uiState,
              webCommands = viewModel.webCommands,
              onBack = viewModel::goBackInBrowser,
              onReloadOrStop = viewModel::reloadOrStop,
              onToggleBookmark = viewModel::toggleCurrentBookmark,
              onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
              onVerticalReelExtracted = viewModel::openVerticalReelFromJson,
              onEpisodePlayerDetected = viewModel::onEpisodePlayerDetected,
              onStreamSniffed = viewModel::onStreamSniffed,
              onPageStarted = viewModel::onPageStarted,
              onUrlVisited = viewModel::onUrlVisited,
              onPageFinished = viewModel::onPageFinished,
              onProgressChanged = viewModel::onProgressChanged,
              onTitleChanged = viewModel::onTitleChanged,
              onBlockedEvent = viewModel::onBlockedEvent,
              onPageLoadError = viewModel::onPageLoadError,
              onEnterFullscreen = { view, callback ->
                fullscreenView = view
                fullscreenCallback = callback
                viewModel.setFullscreenVideo(true)
              },
              onExitFullscreen = {
                fullscreenCallback = null
                fullscreenView = null
                viewModel.setFullscreenVideo(false)
              },
              modifier = Modifier.fillMaxSize(),
            )

            when (uiState.activeTab) {
              AppTab.BROWSE -> Unit
              AppTab.SEARCH -> {
                SearchScreen(
                  activeBaseDomain = uiState.settings.baseDomain,
                  recentSearches = uiState.settings.recentSearches,
                  onSubmitSearch = viewModel::submitSearch,
                  onQuickHome = viewModel::goHome,
                  onClearRecent = viewModel::clearRecentSearches,
                  onBackToBrowse = { viewModel.selectTab(AppTab.BROWSE) },
                  modifier = Modifier.fillMaxSize(),
                )
              }
              AppTab.WATCHLIST -> {
                WatchlistScreen(
                  items = uiState.watchlist,
                  onOpenItem = { item -> viewModel.openUrlInBrowse(item.url) },
                  onDeleteItem = viewModel::removeWatchlistItem,
                  onBrowseDramas = { viewModel.selectTab(AppTab.BROWSE) },
                  onBackToBrowse = { viewModel.selectTab(AppTab.BROWSE) },
                  modifier = Modifier.fillMaxSize(),
                )
              }
              AppTab.SETTINGS -> {
                SettingsScreen(
                  settings = uiState.settings,
                  sessionBlockedCount = uiState.sessionBlockedCount,
                  onSaveBaseDomain = viewModel::saveBaseDomain,
                  onResetBaseDomain = viewModel::resetBaseDomain,
                  onToggleShield = viewModel::setShieldEnabled,
                  onToggleCosmeticHide = viewModel::setCosmeticHideEnabled,
                  onToggleAutoLandscape = viewModel::setAutoLandscapeFullscreen,
                  onToggleAutoVerticalReel = viewModel::setAutoOpenVerticalReel,
                  onClearCache = viewModel::clearBrowserCache,
                  onOpenShieldLog = { viewModel.setShieldSheetVisible(true) },
                  onBackToBrowse = { viewModel.selectTab(AppTab.BROWSE) },
                  modifier = Modifier.fillMaxSize(),
                )
              }
            }
          }
        }
      }
    }

    if (uiState.verticalReel.isActive) {
      VerticalReelScreen(
        reelState = uiState.verticalReel,
        activeBaseDomain = uiState.settings.baseDomain,
        shieldEnabled = uiState.settings.shieldEnabled,
        cosmeticHideEnabled = uiState.settings.cosmeticHideEnabled,
        sessionBlockedCount = uiState.sessionBlockedCount,
        watchlist = uiState.watchlist,
        sniffedStreams = uiState.sniffedStreams,
        streamHeaders = uiState.streamHeaders,
        onClose = viewModel::closeVerticalReel,
        onToggleAutoNext = viewModel::toggleVerticalAutoNext,
        onPageChanged = viewModel::onVerticalPageChanged,
        onToggleBookmark = { url, title -> viewModel.toggleCurrentBookmark(url, title) },
        onStreamSniffed = viewModel::onStreamSniffed,
        onBlockedEvent = viewModel::onBlockedEvent,
        onOpenShieldSheet = { viewModel.setShieldSheetVisible(true) },
      )
    }

    if (uiState.isShieldSheetVisible) {
      ShieldLogSheet(
        shieldEnabled = uiState.settings.shieldEnabled,
        sessionBlockedCount = uiState.sessionBlockedCount,
        totalBlockedCount = uiState.settings.totalBlockedCount,
        blockedEvents = uiState.blockedEvents,
        onClearLog = viewModel::clearBlockedEventsLog,
        onDismiss = { viewModel.setShieldSheetVisible(false) },
      )
    }

    // Fullscreen custom video player overlay above all app chrome.
    fullscreenView?.let { customView ->
      AndroidView(
        factory = { ctx ->
          FrameLayout(ctx).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            (customView.parent as? ViewGroup)?.removeView(customView)
            addView(
              customView,
              FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              ),
            )
          }
        },
        modifier = Modifier.fillMaxSize().background(Color.Black).testTag("fullscreen_video_host"),
      )
    }
  }
}
