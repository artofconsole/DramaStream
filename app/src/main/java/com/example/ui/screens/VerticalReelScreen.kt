package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.DomainConfig
import com.example.data.local.WatchlistItem
import com.example.ui.EpisodeEntry
import com.example.ui.SniffedStreamInfo
import com.example.ui.VerticalReelState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ShieldEmerald
import com.example.ui.theme.ShieldEmeraldContainer
import com.example.webview.AdShieldEngine
import com.example.webview.DramaWebChromeClient
import com.example.webview.DramaWebViewClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class ReelJsBridge(
  private val onBlockedFromJs: (reason: String, host: String) -> Unit,
  private val onVideoStreamFoundFromJs: (pageUrl: String, streamUrl: String) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onBlocked(target: String?, kind: String?) {
    val host = DomainConfig.extractHost(target) ?: target?.take(48).orEmpty().ifBlank { "popup" }
    mainHandler.post { onBlockedFromJs("Açılır pencere engellendi ($kind)", host) }
  }

  @JavascriptInterface
  fun onVideoStreamFound(pageUrl: String?, streamUrl: String?) {
    if (!pageUrl.isNullOrBlank() && !streamUrl.isNullOrBlank()) {
      mainHandler.post { onVideoStreamFoundFromJs(pageUrl, streamUrl) }
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
fun VerticalReelScreen(
  reelState: VerticalReelState,
  activeBaseDomain: String,
  shieldEnabled: Boolean,
  cosmeticHideEnabled: Boolean,
  sessionBlockedCount: Int,
  watchlist: List<WatchlistItem>,
  sniffedStreams: Map<String, String>,
  streamHeaders: Map<String, SniffedStreamInfo>,
  onClose: () -> Unit,
  onToggleAutoNext: () -> Unit,
  onPageChanged: (Int) -> Unit,
  onToggleBookmark: (url: String, title: String) -> Unit,
  onStreamSniffed: (pageUrl: String, streamUrl: String, referer: String?, origin: String?) -> Unit,
  onBlockedEvent: (reason: String, host: String) -> Unit,
  onOpenShieldSheet: () -> Unit,
) {
  BackHandler(onBack = onClose)

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val pagerState =
    rememberPagerState(
      initialPage = reelState.initialPageIndex.coerceIn(0, (reelState.episodes.size - 1).coerceAtLeast(0)),
      pageCount = { reelState.episodes.size },
    )

  var showEpisodeSheet by remember { mutableStateOf(false) }
  var isFillCrop by remember { mutableStateOf(true) }
  var isMuted by remember { mutableStateOf(false) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  val forcedWebFallbackStreams = remember { mutableStateMapOf<String, Boolean>() }
  val retryStepByStream = remember { mutableStateMapOf<String, Int>() }
  val retryForceHlsByStream = remember { mutableStateMapOf<String, Boolean>() }
  var webReloadSignal by remember { mutableLongStateOf(0L) }

  val activeEpisode = reelState.episodes.getOrNull(pagerState.currentPage)
  val activeEpKey = activeEpisode?.url?.trim()?.substringBefore('#')?.trimEnd('/').orEmpty()
  val activeStreamUrl = activeEpisode?.streamUrl ?: sniffedStreams[activeEpKey]
  val useNativeForActive =
    activeEpisode != null &&
      !activeStreamUrl.isNullOrBlank() &&
      forcedWebFallbackStreams[activeStreamUrl] != true

  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(false) }
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var showCenterStatusBadge by remember { mutableStateOf(false) }

  val latestAutoNext by rememberUpdatedState(reelState.autoNextEnabled)
  val latestPage by rememberUpdatedState(pagerState.currentPage)
  val latestEpisodesSize by rememberUpdatedState(reelState.episodes.size)
  val latestActiveEpisodeUrl by rememberUpdatedState(activeEpisode?.url.orEmpty())
  val latestActiveStreamUrl by rememberUpdatedState(activeStreamUrl.orEmpty())
  val latestStreamHeaders by rememberUpdatedState(streamHeaders)

  val activeRetryStep = if (!activeStreamUrl.isNullOrBlank()) retryStepByStream[activeStreamUrl] ?: 0 else 0
  val activeRetryForceHls =
    if (!activeStreamUrl.isNullOrBlank()) retryForceHlsByStream[activeStreamUrl] == true else false
  val latestRetryStep by rememberUpdatedState(activeRetryStep)
  val latestRetryForceHls by rememberUpdatedState(activeRetryForceHls)

  val exoPlayer = remember(activeBaseDomain) {
    val ua =
      try {
        WebSettings.getDefaultUserAgent(context).replace("; wv", "")
      } catch (_: Exception) {
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
      }
    val baseHttpFactory =
      DefaultHttpDataSource.Factory()
        .setUserAgent(ua)
        .setAllowCrossProtocolRedirects(true)

    val cookieAwareFactory = DataSource.Factory {
      val ds = baseHttpFactory.createDataSource()
      object : DataSource by ds {
        override fun open(dataSpec: DataSpec): Long {
          val targetUri = dataSpec.uri.toString()
          val cookie = CookieManager.getInstance().getCookie(targetUri)
          if (!cookie.isNullOrBlank()) {
            ds.setRequestProperty("Cookie", cookie)
          }
          val meta = latestStreamHeaders[targetUri] ?: latestStreamHeaders[latestActiveStreamUrl]
          val keepHeaders = latestRetryStep == 0 || latestRetryForceHls
          if (keepHeaders) {
            val referer = meta?.referer?.takeIf { it.isNotBlank() } ?: latestActiveEpisodeUrl
            if (referer.isNotBlank()) {
              ds.setRequestProperty("Referer", referer)
            }
            val origin = meta?.origin?.takeIf { it.isNotBlank() }
            if (!origin.isNullOrBlank()) {
              ds.setRequestProperty("Origin", origin)
            }
          }
          return ds.open(dataSpec)
        }
      }
    }

    ExoPlayer.Builder(context)
      .setMediaSourceFactory(DefaultMediaSourceFactory(cookieAwareFactory))
      .build()
      .apply {
        repeatMode = Player.REPEAT_MODE_OFF
      }
  }

  DisposableEffect(exoPlayer) {
    val listener =
      object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          isBuffering = playbackState == Player.STATE_BUFFERING
          if (playbackState == Player.STATE_READY) {
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
          }
          if (
            playbackState == Player.STATE_ENDED &&
              latestAutoNext &&
              latestPage < latestEpisodesSize - 1
          ) {
            scope.launch { pagerState.animateScrollToPage(latestPage + 1) }
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          val failedStream = latestActiveStreamUrl
          if (failedStream.isNotBlank()) {
            val step = retryStepByStream[failedStream] ?: 0
            if (step == 0) {
              val isContainerMismatch =
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                  error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
              retryForceHlsByStream[failedStream] = isContainerMismatch
              retryStepByStream[failedStream] = 1
            } else {
              forcedWebFallbackStreams[failedStream] = true
            }
          }
        }
      }
    exoPlayer.addListener(listener)
    onDispose {
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  LaunchedEffect(pagerState.currentPage) {
    onPageChanged(pagerState.currentPage)
    currentPositionMs = 0L
    durationMs = 0L
  }

  LaunchedEffect(
    activeEpisode?.url,
    activeStreamUrl,
    useNativeForActive,
    activeRetryStep,
    activeRetryForceHls,
  ) {
    if (useNativeForActive && !activeStreamUrl.isNullOrBlank()) {
      val itemBuilder = MediaItem.Builder().setUri(activeStreamUrl)
      if (
        activeStreamUrl.contains(".m3u8", ignoreCase = true) ||
          activeStreamUrl.contains("mpegurl", ignoreCase = true) ||
          activeRetryForceHls
      ) {
        itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
      }
      exoPlayer.setMediaItem(itemBuilder.build())
      exoPlayer.prepare()
      exoPlayer.playWhenReady = true
    } else {
      exoPlayer.pause()
      exoPlayer.clearMediaItems()
    }
  }

  LaunchedEffect(isMuted) {
    exoPlayer.volume = if (isMuted) 0f else 1f
  }

  LaunchedEffect(playbackSpeed) {
    exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
  }

  LaunchedEffect(useNativeForActive, isPlaying) {
    while (useNativeForActive) {
      currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      durationMs = exoPlayer.duration.coerceAtLeast(0L)
      delay(250L)
    }
  }

  LaunchedEffect(showCenterStatusBadge) {
    if (showCenterStatusBadge) {
      delay(700L)
      showCenterStatusBadge = false
    }
  }

  Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("vertical_reel_screen")) {
    VerticalPager(
      state = pagerState,
      modifier = Modifier.fillMaxSize().testTag("vertical_reel_pager"),
      beyondViewportPageCount = 0,
    ) { pageIndex ->
      val episode = reelState.episodes[pageIndex]
      val isCurrentPage = pagerState.currentPage == pageIndex
      val epKey = episode.url.trim().substringBefore('#').trimEnd('/')
      val pageStreamUrl = episode.streamUrl ?: sniffedStreams[epKey]
      val isNativePage =
        !pageStreamUrl.isNullOrBlank() && forcedWebFallbackStreams[pageStreamUrl] != true

      Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (isCurrentPage && isNativePage) {
          NativeExoReelPlayer(
            exoPlayer = exoPlayer,
            isFillCrop = isFillCrop,
            onSingleTap = {
              if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
              showCenterStatusBadge = true
            },
            onDoubleTapLeft = {
              val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
              exoPlayer.seekTo(target)
            },
            onDoubleTapRight = {
              val dur = exoPlayer.duration.coerceAtLeast(0L)
              val target =
                if (dur > 0L) (exoPlayer.currentPosition + 10_000L).coerceAtMost(dur)
                else exoPlayer.currentPosition + 10_000L
              exoPlayer.seekTo(target)
            },
          )
        } else if (isCurrentPage) {
          VerticalWebEpisodePlayer(
            episode = episode,
            activeBaseDomain = activeBaseDomain,
            shieldEnabled = shieldEnabled,
            cosmeticHideEnabled = cosmeticHideEnabled,
            reloadSignal = webReloadSignal,
            onStreamSniffed = { stream, ref, org -> onStreamSniffed(episode.url, stream, ref, org) },
            onBlockedEvent = onBlockedEvent,
          )
        } else {
          // Lightweight dark placeholder for adjacent pages while swiping
          Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text(
              text = episode.title,
              style = MaterialTheme.typography.titleMedium,
              color = Color.White.copy(alpha = 0.7f),
            )
          }
        }
      }
    }

    // Center Play/Pause Tap Feedback & Buffering Indicator
    if (useNativeForActive && isBuffering) {
      CircularProgressIndicator(
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.align(Alignment.Center).size(46.dp),
      )
    }

    AnimatedVisibility(
      visible = useNativeForActive && showCenterStatusBadge,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center),
    ) {
      Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.6f),
        modifier = Modifier.size(72.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isPlaying) Icons.Default.PlayArrow else Icons.Default.Pause,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(38.dp),
          )
        }
      }
    }

    // Top Gradient Overlay Bar
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.TopCenter)
          .background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent))
          )
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onClose,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .testTag("vertical_reel_close"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
              tint = Color.White,
            )
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.55f),
          ) {
            Text(
              text = "${pagerState.currentPage + 1} / ${reelState.episodes.size}",
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(50),
          color =
            if (reelState.autoNextEnabled) MaterialTheme.colorScheme.primaryContainer
            else Color.Black.copy(alpha = 0.55f),
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .clickable(onClick = onToggleAutoNext)
              .testTag("vertical_auto_next_chip"),
        ) {
          Text(
            text =
              "${stringResource(R.string.reel_auto_next)}: ${if (reelState.autoNextEnabled) "Açık" else "Kapalı"}",
            style = MaterialTheme.typography.labelMedium,
            color =
              if (reelState.autoNextEnabled) MaterialTheme.colorScheme.onPrimaryContainer
              else Color.White.copy(alpha = 0.8f),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }

    // Bottom Gradient Overlay: Title + Swipe Hint + Custom ExoPlayer Scrub Bar
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.BottomCenter)
          .background(
            Brush.verticalGradient(
              listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.65f),
                Color.Black.copy(alpha = 0.9f),
              )
            )
          )
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(start = 16.dp, end = 80.dp, top = 28.dp, bottom = 14.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = reelState.seriesTitle,
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = activeEpisode?.title.orEmpty(),
          style = MaterialTheme.typography.bodyMedium,
          color = AmberGold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (useNativeForActive && durationMs > 0L) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = formatDurationMs(currentPositionMs),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.85f),
            )
            Slider(
              value = (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
              onValueChange = { fraction ->
                val target = (fraction * durationMs).toLong()
                currentPositionMs = target
                exoPlayer.seekTo(target)
              },
              colors =
                SliderDefaults.colors(
                  thumbColor = MaterialTheme.colorScheme.primary,
                  activeTrackColor = MaterialTheme.colorScheme.primary,
                  inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                ),
              modifier = Modifier.weight(1f).height(24.dp),
            )
            Text(
              text = formatDurationMs(durationMs),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.85f),
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.KeyboardArrowUp,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(16.dp),
          )
          Text(
            text =
              if (pagerState.currentPage < reelState.episodes.lastIndex) {
                stringResource(R.string.reel_swipe_hint)
              } else {
                stringResource(R.string.reel_last_episode)
              },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
          )
        }
      }
    }

    // TikTok-Style Right Vertical Action Rail
    val isBookmarked = activeEpisode != null && watchlist.any { it.url == activeEpisode.url }
    Column(
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(end = 10.dp, bottom = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ReelActionButton(
        icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
        label = "Favori",
        tint = if (isBookmarked) AmberGold else Color.White,
        testTag = "reel_bookmark_button",
        onClick = {
          activeEpisode?.let { onToggleBookmark(it.url, it.title) }
        },
      )

      ReelActionButton(
        icon = Icons.AutoMirrored.Filled.FormatListBulleted,
        label = "${reelState.episodes.size} Blm",
        tint = Color.White,
        testTag = "reel_episodes_button",
        onClick = { showEpisodeSheet = true },
      )

      if (useNativeForActive) {
        ReelActionButton(
          icon = if (isFillCrop) Icons.Default.AspectRatio else Icons.Default.FitScreen,
          label =
            stringResource(if (isFillCrop) R.string.reel_fill else R.string.reel_fit),
          tint = Color.White,
          testTag = "reel_aspect_button",
          onClick = { isFillCrop = !isFillCrop },
        )

        ReelActionButton(
          icon = Icons.Default.Speed,
          label = "${playbackSpeed}x",
          tint = if (playbackSpeed != 1.0f) AmberGold else Color.White,
          testTag = "reel_speed_button",
          onClick = {
            playbackSpeed =
              when (playbackSpeed) {
                1.0f -> 1.25f
                1.25f -> 1.5f
                1.5f -> 2.0f
                else -> 1.0f
              }
          },
        )

        ReelActionButton(
          icon =
            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
            else Icons.AutoMirrored.Filled.VolumeUp,
          label = stringResource(if (isMuted) R.string.reel_mute else R.string.reel_unmute),
          tint = Color.White,
          testTag = "reel_mute_button",
          onClick = { isMuted = !isMuted },
        )
      } else {
        ReelActionButton(
          icon = Icons.Default.Refresh,
          label = "Yenile",
          tint = Color.White,
          testTag = "reel_web_reload_button",
          onClick = { webReloadSignal++ },
        )
      }

      if (!activeStreamUrl.isNullOrBlank()) {
        val forcedWeb = forcedWebFallbackStreams[activeStreamUrl] == true
        ReelActionButton(
          icon = Icons.Default.Web,
          label =
            stringResource(if (forcedWeb) R.string.reel_web_player else R.string.reel_native_player),
          tint = if (!forcedWeb) ShieldEmerald else Color.White,
          testTag = "reel_player_mode_button",
          onClick = {
            if (forcedWeb) {
              retryStepByStream[activeStreamUrl] = 0
            }
            forcedWebFallbackStreams[activeStreamUrl] = !forcedWeb
          },
        )
      }

      ReelActionButton(
        icon = Icons.Default.Shield,
        label = sessionBlockedCount.toString(),
        tint = ShieldEmerald,
        containerColor = ShieldEmeraldContainer.copy(alpha = 0.85f),
        testTag = "reel_shield_button",
        onClick = onOpenShieldSheet,
      )
    }

    if (showEpisodeSheet) {
      EpisodePickerSheet(
        seriesTitle = reelState.seriesTitle,
        episodes = reelState.episodes,
        currentIndex = pagerState.currentPage,
        onSelectEpisode = { idx ->
          showEpisodeSheet = false
          scope.launch { pagerState.scrollToPage(idx) }
        },
        onDismiss = { showEpisodeSheet = false },
      )
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun NativeExoReelPlayer(
  exoPlayer: ExoPlayer,
  isFillCrop: Boolean,
  onSingleTap: () -> Unit,
  onDoubleTapLeft: () -> Unit,
  onDoubleTapRight: () -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures(
          onTap = { onSingleTap() },
          onDoubleTap = { offset ->
            if (offset.x < size.width / 2f) onDoubleTapLeft() else onDoubleTapRight()
          },
        )
      }
  ) {
    AndroidView(
      factory = { ctx ->
        PlayerView(ctx).apply {
          useController = false
          player = exoPlayer
          setBackgroundColor(android.graphics.Color.BLACK)
          resizeMode =
            if (isFillCrop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
      },
      update = { view ->
        view.player = exoPlayer
        view.resizeMode =
          if (isFillCrop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
          else AspectRatioFrameLayout.RESIZE_MODE_FIT
      },
      modifier = Modifier.fillMaxSize(),
    )
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VerticalWebEpisodePlayer(
  episode: EpisodeEntry,
  activeBaseDomain: String,
  shieldEnabled: Boolean,
  cosmeticHideEnabled: Boolean,
  reloadSignal: Long,
  onStreamSniffed: (streamUrl: String, referer: String?, origin: String?) -> Unit,
  onBlockedEvent: (reason: String, host: String) -> Unit,
) {
  val context = LocalContext.current
  val latestBaseDomain by rememberUpdatedState(activeBaseDomain)
  val latestShieldEnabled by rememberUpdatedState(shieldEnabled)
  val latestCosmetic by rememberUpdatedState(cosmeticHideEnabled)

  val webView = remember(episode.url) {
    WebView(context).apply {
      layoutParams =
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        )
      setBackgroundColor(Color.Black.toArgb())
      settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        mediaPlaybackRequiresUserGesture = false
        setSupportMultipleWindows(true)
        javaScriptCanOpenWindowsAutomatically = false
        useWideViewPort = true
        loadWithOverviewMode = true
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = userAgentString.replace("; wv", "")
      }
      val cookieManager = CookieManager.getInstance()
      cookieManager.setAcceptCookie(true)
      cookieManager.setAcceptThirdPartyCookies(this, true)

      addJavascriptInterface(
        ReelJsBridge(
          onBlockedFromJs = onBlockedEvent,
          onVideoStreamFoundFromJs = { pageHref, streamUrl ->
            onStreamSniffed(streamUrl, pageHref, null)
          },
        ),
        "DramaShieldBridge",
      )

      webViewClient =
        DramaWebViewClient(
          getActiveBaseDomain = { latestBaseDomain },
          isShieldEnabled = { latestShieldEnabled },
          isCosmeticHideEnabled = { latestCosmetic },
          onPageStartedCallback = {},
          onUrlVisitedCallback = { _, _ -> },
          onPageFinishedCallback = { _, _ ->
            evaluateJavascript(AdShieldEngine.buildVerticalFocusScript(), null)
          },
          onNavigationBlocked = onBlockedEvent,
          onPageLoadError = { _, _ -> },
          onStreamSniffed = onStreamSniffed,
        )

      webChromeClient =
        DramaWebChromeClient(
          getActiveBaseDomain = { latestBaseDomain },
          isShieldEnabled = { latestShieldEnabled },
          onProgressChangedCallback = {},
          onTitleChangedCallback = {},
          onPopupBlocked = onBlockedEvent,
          onEnterFullscreen = { _, callback -> callback.onCustomViewHidden() },
          onExitFullscreen = {},
        )
    }
  }

  DisposableEffect(webView, episode.url) {
    webView.loadUrl(episode.url)
    onDispose {
      webView.onPause()
      webView.loadUrl("about:blank")
      webView.stopLoading()
      webView.destroy()
    }
  }

  LaunchedEffect(reloadSignal) {
    if (reloadSignal > 0L) {
      webView.reload()
    }
  }

  AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun ReelActionButton(
  icon: ImageVector,
  label: String,
  tint: Color,
  testTag: String,
  onClick: () -> Unit,
  containerColor: Color = Color.Black.copy(alpha = 0.5f),
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 4.dp, vertical = 2.dp)
        .testTag(testTag),
  ) {
    Surface(
      shape = CircleShape,
      color = containerColor,
      modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = Color.White,
      maxLines = 1,
    )
  }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpisodePickerSheet(
  seriesTitle: String,
  episodes: List<EpisodeEntry>,
  currentIndex: Int,
  onSelectEpisode: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "${stringResource(R.string.reel_episodes_title)} • $seriesTitle",
        style = MaterialTheme.typography.titleLarge,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        itemsIndexed(episodes) { index, ep ->
          val selected = index == currentIndex
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(
                  if (selected) MaterialTheme.colorScheme.primaryContainer
                  else MaterialTheme.colorScheme.surfaceVariant
                )
                .border(
                  1.dp,
                  if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                  MaterialTheme.shapes.medium,
                )
                .clickable { onSelectEpisode(index) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Default.PlayArrow,
              contentDescription = null,
              tint =
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "${index + 1}. ${ep.title}",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

private fun formatDurationMs(ms: Long): String {
  val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return "%02d:%02d".format(minutes, seconds)
}
