package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.DomainConfig
import com.example.ui.AppTab
import com.example.ui.DramaUiState
import com.example.ui.WebCommand
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ObsidianBg
import com.example.webview.AdShieldEngine
import com.example.webview.DramaWebChromeClient
import com.example.webview.DramaWebViewClient
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow

private enum class BrowseGestureMode {
  UNDECIDED,
  SWIPE_BACK,
  PULL_REFRESH,
  CANCELLED,
}

private class JsShieldBridge(
  private val onBlockedFromJs: (reason: String, host: String) -> Unit,
  private val onSearchFallbackFromJs: (query: String) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onBlocked(target: String?, kind: String?) {
    val host = DomainConfig.extractHost(target) ?: target?.take(48).orEmpty().ifBlank { "popup" }
    val reason =
      when (kind) {
        "window.open" -> "Açılır pencere (window.open) engellendi"
        "target=_blank popup" -> "Yeni sekme açılır penceresi engellendi"
        "overlay" -> "Görünmez tıklama tuzağı katmanı kaldırıldı"
        else -> "Site dışı açılır pencere bağlantısı engellendi"
      }
    mainHandler.post { onBlockedFromJs(reason, host) }
  }

  @JavascriptInterface
  fun onSearchFallback(query: String?) {
    val q = query?.trim().orEmpty()
    if (q.isNotEmpty()) {
      mainHandler.post { onSearchFallbackFromJs(q) }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowseScreen(
  uiState: DramaUiState,
  webCommands: Flow<WebCommand>,
  onBack: () -> Unit,
  onReloadOrStop: () -> Unit,
  onToggleBookmark: (liveUrl: String?, liveTitle: String?) -> Unit,
  onOpenSettings: () -> Unit,
  onVerticalReelExtracted: (jsonPayload: String?, fallbackUrl: String, fallbackTitle: String) -> Unit,
  onEpisodePlayerDetected: (pageUrl: String) -> Unit,
  onStreamSniffed: (pageUrl: String?, streamUrl: String, referer: String?, origin: String?) -> Unit,
  onPageStarted: (url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
  onUrlVisited: (url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
  onPageFinished: (url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
  onProgressChanged: (progress: Int, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
  onTitleChanged: (String?) -> Unit,
  onBlockedEvent: (reason: String, host: String) -> Unit,
  onPageLoadError: (description: String) -> Unit,
  onEnterFullscreen: (View, WebChromeClient.CustomViewCallback) -> Unit,
  onExitFullscreen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val viewConfiguration = LocalViewConfiguration.current
  val latestState by rememberUpdatedState(uiState)
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var pendingSearchQuery by remember { mutableStateOf<String?>(null) }
  var isWebViewDisposed by remember { mutableStateOf(false) }
  var lastCommittedWebUrl by remember { mutableStateOf("") }

  var isSwipeBackActive by remember { mutableStateOf(false) }
  var swipeBackProgress by remember { mutableFloatStateOf(0f) }

  var isPullRefreshActive by remember { mutableStateOf(false) }
  var pullRefreshProgress by remember { mutableFloatStateOf(0f) }
  var pullRefreshTriggered by remember { mutableStateOf(false) }

  val webView = remember {
    WebView(context).apply {
      layoutParams =
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        )
      setBackgroundColor(ObsidianBg.toArgb())
      isFocusable = true
      isFocusableInTouchMode = true

      settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        mediaPlaybackRequiresUserGesture = false
        setSupportMultipleWindows(true)
        javaScriptCanOpenWindowsAutomatically = false
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        allowFileAccess = false
        allowContentAccess = true
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = userAgentString.replace("; wv", "")
      }

      val cookieManager = CookieManager.getInstance()
      cookieManager.setAcceptCookie(true)
      cookieManager.setAcceptThirdPartyCookies(this, true)

      addJavascriptInterface(
        JsShieldBridge(
          onBlockedFromJs = { reason, host -> onBlockedEvent(reason, host) },
          onSearchFallbackFromJs = { query ->
            val fallbackUrl = DomainConfig.buildSearchUrl(latestState.settings.baseDomain, query)
            if (url != fallbackUrl) {
              loadUrl(fallbackUrl)
            }
          },
        ),
        "DramaShieldBridge",
      )

      webViewClient =
        DramaWebViewClient(
          getActiveBaseDomain = { latestState.settings.baseDomain },
          isShieldEnabled = { latestState.settings.shieldEnabled },
          isCosmeticHideEnabled = { latestState.settings.cosmeticHideEnabled },
          onPageStartedCallback = { url ->
            lastCommittedWebUrl = url
            onPageStarted(url, canGoBack(), canGoForward())
          },
          onUrlVisitedCallback = { visitedUrl, title ->
            lastCommittedWebUrl = visitedUrl
            onUrlVisited(visitedUrl, title, canGoBack(), canGoForward())
            if (
              latestState.settings.autoOpenVerticalReel &&
                !latestState.verticalReel.isActive &&
                latestState.activeTab == AppTab.BROWSE
            ) {
              postDelayed(
                {
                  if (
                    !isWebViewDisposed &&
                      isAttachedToWindow &&
                      latestState.settings.autoOpenVerticalReel &&
                      !latestState.verticalReel.isActive &&
                      latestState.activeTab == AppTab.BROWSE
                  ) {
                    evaluateJavascript(
                      AdShieldEngine.buildDetectEpisodePlayerScript(latestState.settings.baseDomain)
                    ) { res ->
                      if (!isWebViewDisposed && res?.contains("READY") == true) {
                        onEpisodePlayerDetected(visitedUrl)
                      }
                    }
                  }
                },
                400L,
              )
            }
          },
          onPageFinishedCallback = { finishedUrl, title ->
            lastCommittedWebUrl = finishedUrl
            pullRefreshTriggered = false
            onPageFinished(finishedUrl, title, canGoBack(), canGoForward())
            val queued = pendingSearchQuery
            if (latestState.verticalReel.isActive || latestState.activeTab != AppTab.BROWSE) {
              evaluateJavascript(AdShieldEngine.buildPauseBackgroundMediaScript(), null)
              onPause()
            } else if (!queued.isNullOrBlank()) {
              pendingSearchQuery = null
              evaluateJavascript(AdShieldEngine.buildSiteSearchScript(queued), null)
            } else if (latestState.settings.autoOpenVerticalReel) {
              postDelayed(
                {
                  if (
                    !isWebViewDisposed &&
                      isAttachedToWindow &&
                      latestState.settings.autoOpenVerticalReel &&
                      !latestState.verticalReel.isActive &&
                      latestState.activeTab == AppTab.BROWSE
                  ) {
                    evaluateJavascript(
                      AdShieldEngine.buildDetectEpisodePlayerScript(latestState.settings.baseDomain)
                    ) { res ->
                      if (!isWebViewDisposed && res?.contains("READY") == true) {
                        onEpisodePlayerDetected(finishedUrl)
                      }
                    }
                  }
                },
                300L,
              )
            }
          },
          onNavigationBlocked = { reason, host -> onBlockedEvent(reason, host) },
          onPageLoadError = { _, description ->
            pullRefreshTriggered = false
            onPageLoadError(description)
          },
          onStreamSniffed = { streamUrl, referer, origin ->
            onStreamSniffed(
              lastCommittedWebUrl.ifBlank { latestState.currentUrl },
              streamUrl,
              referer,
              origin,
            )
          },
        )

      webChromeClient =
        DramaWebChromeClient(
          getActiveBaseDomain = { latestState.settings.baseDomain },
          isShieldEnabled = { latestState.settings.shieldEnabled },
          onProgressChangedCallback = { progress ->
            onProgressChanged(progress, canGoBack(), canGoForward())
          },
          onTitleChangedCallback = onTitleChanged,
          onPopupBlocked = { reason, host -> onBlockedEvent(reason, host) },
          onEnterFullscreen = onEnterFullscreen,
          onExitFullscreen = onExitFullscreen,
        )
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(webView, lifecycleOwner) {
    isWebViewDisposed = false
    webViewRef = webView
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          if (!latestState.verticalReel.isActive && latestState.activeTab == AppTab.BROWSE) {
            webView.onResume()
          }
        }
        Lifecycle.Event.ON_PAUSE -> webView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      isWebViewDisposed = true
      lifecycleOwner.lifecycle.removeObserver(observer)
      webView.onPause()
      webView.loadUrl("about:blank")
      webView.stopLoading()
      webView.destroy()
      webViewRef = null
    }
  }

  // Silence background site media completely whenever Vertical Reel Mode or another tab is open.
  val shouldPauseBackgroundWeb =
    uiState.verticalReel.isActive || uiState.activeTab != AppTab.BROWSE
  LaunchedEffect(shouldPauseBackgroundWeb, webViewRef) {
    val wv = webViewRef ?: return@LaunchedEffect
    if (shouldPauseBackgroundWeb) {
      wv.evaluateJavascript(AdShieldEngine.buildPauseBackgroundMediaScript(), null)
      wv.onPause()
    } else {
      wv.onResume()
      wv.evaluateJavascript(AdShieldEngine.buildResumeBackgroundMediaScript(), null)
    }
  }

  LaunchedEffect(webCommands, webViewRef) {
    val wv = webViewRef ?: return@LaunchedEffect
    webCommands.collect { command ->
      when (command) {
        is WebCommand.LoadUrl -> {
          pendingSearchQuery = null
          wv.loadUrl(command.url)
        }
        is WebCommand.SearchOnSite -> {
          val currentHost = DomainConfig.extractHost(wv.url)
          val onBaseDomain =
            DomainConfig.isSameOrSubdomain(currentHost, latestState.settings.baseDomain) &&
              latestState.pageLoadError == null &&
              !latestState.isLoading
          if (onBaseDomain) {
            wv.evaluateJavascript(AdShieldEngine.buildSiteSearchScript(command.query), null)
          } else {
            pendingSearchQuery = command.query
            wv.loadUrl(DomainConfig.buildHomeUrl(latestState.settings.baseDomain))
          }
        }
        WebCommand.ExtractAndOpenVerticalReel -> {
          val fallbackUrl = wv.url.orEmpty()
          val fallbackTitle = wv.title.orEmpty()
          wv.evaluateJavascript(
            AdShieldEngine.buildExtractEpisodePlaylistScript(latestState.settings.baseDomain)
          ) { rawJson ->
            val unquoted =
              if (!rawJson.isNullOrBlank() && rawJson != "null") {
                try {
                  org.json.JSONTokener(rawJson).nextValue()?.toString()
                } catch (_: Exception) {
                  null
                }
              } else {
                null
              }
            wv.evaluateJavascript(AdShieldEngine.buildPauseBackgroundMediaScript(), null)
            wv.onPause()
            onVerticalReelExtracted(unquoted, fallbackUrl, fallbackTitle)
          }
        }
        WebCommand.Reload -> wv.reload()
        WebCommand.StopLoading -> wv.stopLoading()
        WebCommand.GoBack -> if (wv.canGoBack()) wv.goBack()
        WebCommand.GoForward -> if (wv.canGoForward()) wv.goForward()
        WebCommand.ClearWebCache -> {
          wv.clearCache(true)
          wv.clearFormData()
          CookieManager.getInstance().removeAllCookies(null)
          CookieManager.getInstance().flush()
          wv.reload()
        }
      }
    }
  }

  val edgeZonePx = with(density) { 88.dp.toPx() }
  val backThresholdPx = with(density) { 68.dp.toPx() }
  val pullThresholdPx = with(density) { 80.dp.toPx() }
  val touchSlopPx = viewConfiguration.touchSlop

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (
              latestState.verticalReel.isActive ||
                latestState.activeTab != AppTab.BROWSE ||
                latestState.pageLoadError != null
            ) {
              return@awaitEachGesture
            }

            val canSwipeBack = latestState.canGoBack && down.position.x <= edgeZonePx
            val canPullRefresh = !(webViewRef?.canScrollVertically(-1) ?: true)
            if (!canSwipeBack && !canPullRefresh) {
              return@awaitEachGesture
            }

            var mode = BrowseGestureMode.UNDECIDED
            var totalDx = 0f
            var totalDy = 0f

            try {
              while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                  if (mode == BrowseGestureMode.SWIPE_BACK && swipeBackProgress >= 1f) {
                    onBack()
                  } else if (mode == BrowseGestureMode.PULL_REFRESH && pullRefreshProgress >= 1f) {
                    pullRefreshTriggered = true
                    webViewRef?.reload()
                  }
                  break
                }

                val delta = change.position - change.previousPosition
                totalDx += delta.x
                totalDy += delta.y

                if (mode == BrowseGestureMode.UNDECIDED) {
                  if (canSwipeBack && totalDx > touchSlopPx && totalDx > abs(totalDy) * 1.4f) {
                    mode = BrowseGestureMode.SWIPE_BACK
                    isSwipeBackActive = true
                  } else if (
                    canPullRefresh && totalDy > touchSlopPx && totalDy > abs(totalDx) * 1.4f
                  ) {
                    val stillAtTop = !(webViewRef?.canScrollVertically(-1) ?: true)
                    if (stillAtTop) {
                      mode = BrowseGestureMode.PULL_REFRESH
                      isPullRefreshActive = true
                    } else {
                      mode = BrowseGestureMode.CANCELLED
                    }
                  } else if (abs(totalDx) > touchSlopPx * 1.5f || abs(totalDy) > touchSlopPx * 1.5f) {
                    mode = BrowseGestureMode.CANCELLED
                  }
                }

                when (mode) {
                  BrowseGestureMode.SWIPE_BACK -> {
                    change.consume()
                    swipeBackProgress = (totalDx / backThresholdPx).coerceIn(0f, 1.25f)
                  }
                  BrowseGestureMode.PULL_REFRESH -> {
                    change.consume()
                    pullRefreshProgress = ((totalDy * 0.55f) / pullThresholdPx).coerceIn(0f, 1.3f)
                  }
                  else -> Unit
                }
              }
            } finally {
              isSwipeBackActive = false
              swipeBackProgress = 0f
              isPullRefreshActive = false
              pullRefreshProgress = 0f
            }
          }
        }
  ) {
    AndroidView(
      factory = { webView },
      modifier = Modifier.fillMaxSize().testTag("drama_webview"),
    )

    AnimatedVisibility(
      visible = uiState.isLoading && uiState.loadProgress in 1..99,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      LinearProgressIndicator(
        progress = { uiState.loadProgress / 100f },
        modifier = Modifier.fillMaxWidth().height(2.5.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.4f),
      )
    }

    // Pull-to-refresh indicator
    if (isPullRefreshActive || (pullRefreshTriggered && uiState.isLoading)) {
      val clamped =
        if (pullRefreshTriggered && uiState.isLoading) 1f else pullRefreshProgress.coerceIn(0f, 1f)
      val ready = clamped >= 1f
      val offsetY = with(density) { ((-40).dp + 56.dp * clamped).toPx().roundToInt() }
      Surface(
        shape = CircleShape,
        color =
          if (ready) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier =
          Modifier.align(Alignment.TopCenter)
            .offset { IntOffset(0, offsetY) }
            .size(44.dp)
            .alpha(clamped.coerceAtLeast(0.3f)),
      ) {
        Box(contentAlignment = Alignment.Center) {
          if (pullRefreshTriggered && uiState.isLoading) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(22.dp),
            )
          } else {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = stringResource(R.string.cd_pull_refresh),
              tint =
                if (ready) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.rotate(clamped * 240f),
            )
          }
        }
      }
    }

    // Left-edge swipe-back visual indicator
    if (isSwipeBackActive) {
      val clamped = swipeBackProgress.coerceIn(0f, 1f)
      val ready = swipeBackProgress >= 1f
      val offsetX = with(density) { ((-40).dp + 54.dp * clamped).toPx().roundToInt() }
      Surface(
        shape = CircleShape,
        color =
          if (ready) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier =
          Modifier.align(Alignment.CenterStart)
            .offset { IntOffset(offsetX, 0) }
            .size(46.dp)
            .alpha(clamped.coerceAtLeast(0.25f)),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            tint =
              if (ready) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    // Save-to-Watchlist (Kayıtlı) FAB in the bottom-right corner
    if (uiState.pageLoadError == null) {
      val saved = uiState.isCurrentPageBookmarked
      ExtendedFloatingActionButton(
        onClick = { onToggleBookmark(webViewRef?.url, webViewRef?.title) },
        icon = {
          Icon(
            imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription =
              stringResource(if (saved) R.string.cd_bookmark_remove else R.string.cd_bookmark_add),
          )
        },
        text = {
          Text(
            stringResource(if (saved) R.string.browse_saved_button else R.string.browse_save_button)
          )
        },
        containerColor = if (saved) AmberContainer else MaterialTheme.colorScheme.primary,
        contentColor = if (saved) AmberGold else MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = 18.dp)
            .testTag("browser_bookmark_button"),
      )
    }

    if (uiState.pageLoadError != null) {
      OfflineErrorOverlay(
        errorDetail = uiState.pageLoadError,
        baseDomain = uiState.settings.baseDomain,
        onRetry = onReloadOrStop,
        onOpenSettings = onOpenSettings,
      )
    }
  }
}

@Composable
private fun OfflineErrorOverlay(
  errorDetail: String,
  baseDomain: String,
  onRetry: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              MaterialTheme.colorScheme.background,
              MaterialTheme.colorScheme.surface,
              MaterialTheme.colorScheme.background,
            )
          )
        )
        .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(72.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.WifiOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(34.dp),
          )
        }
      }
      Text(
        text = stringResource(R.string.offline_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
      )
      Text(
        text = "${stringResource(R.string.offline_subtitle)}\n($baseDomain • $errorDetail)",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
          onClick = onRetry,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          modifier = Modifier.testTag("offline_retry_button"),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_retry))
        }
        OutlinedButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("offline_settings_button"),
        ) {
          Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_open_settings))
        }
      }
    }
  }
}
