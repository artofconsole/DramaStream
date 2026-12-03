package com.example.webview

import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

class DramaWebViewClient(
  private val getActiveBaseDomain: () -> String,
  private val isShieldEnabled: () -> Boolean,
  private val isCosmeticHideEnabled: () -> Boolean,
  private val onPageStartedCallback: (url: String) -> Unit,
  private val onUrlVisitedCallback: (url: String, title: String?) -> Unit,
  private val onPageFinishedCallback: (url: String, title: String?) -> Unit,
  private val onNavigationBlocked: (reason: String, host: String) -> Unit,
  private val onPageLoadError: (failingUrl: String, description: String) -> Unit,
  private val onStreamSniffed: (streamUrl: String, referer: String?, origin: String?) -> Unit = { _, _, _ -> },
) : WebViewClient() {

  private val emptyResponseBytes = ByteArray(0)

  override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
    val targetUrl = request?.url?.toString()
    val isMainFrame = request?.isForMainFrame ?: true
    return when (
      val decision =
        AdShieldEngine.evaluateNavigation(
          targetUrl = targetUrl,
          activeBaseDomain = getActiveBaseDomain(),
          isMainFrame = isMainFrame,
          shieldEnabled = isShieldEnabled(),
        )
    ) {
      GuardDecision.Allow -> false
      is GuardDecision.Block -> {
        onNavigationBlocked(decision.reason, decision.targetHost)
        true
      }
    }
  }

  override fun shouldInterceptRequest(
    view: WebView?,
    request: WebResourceRequest?,
  ): WebResourceResponse? {
    val requestUrl = request?.url?.toString()
    return when (
      val decision =
        AdShieldEngine.evaluateSubresource(
          requestUrl = requestUrl,
          activeBaseDomain = getActiveBaseDomain(),
          shieldEnabled = isShieldEnabled(),
        )
    ) {
      GuardDecision.Allow -> {
        val headers = request?.requestHeaders
        if (
          !requestUrl.isNullOrBlank() &&
            (AdShieldEngine.isDirectPlayableStreamUrl(requestUrl) ||
              AdShieldEngine.isVideoRequestHeaders(requestUrl, headers))
        ) {
          val ref =
            headers?.entries?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
          val org =
            headers?.entries?.firstOrNull { it.key.equals("Origin", ignoreCase = true) }?.value
          onStreamSniffed(requestUrl, ref, org)
        }
        super.shouldInterceptRequest(view, request)
      }
      is GuardDecision.Block -> {
        onNavigationBlocked(decision.reason, decision.targetHost)
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(emptyResponseBytes))
      }
    }
  }

  override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
    super.onPageStarted(view, url, favicon)
    if (!url.isNullOrBlank()) {
      onPageStartedCallback(url)
    }
    injectShieldScript(view)
  }

  override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
    super.doUpdateVisitedHistory(view, url, isReload)
    if (!url.isNullOrBlank()) {
      onUrlVisitedCallback(url, view?.title)
    }
    injectShieldScript(view)
  }

  override fun onPageFinished(view: WebView?, url: String?) {
    super.onPageFinished(view, url)
    injectShieldScript(view)
    if (!url.isNullOrBlank()) {
      onPageFinishedCallback(url, view?.title)
    }
  }

  override fun onReceivedError(
    view: WebView?,
    request: WebResourceRequest?,
    error: WebResourceError?,
  ) {
    super.onReceivedError(view, request, error)
    if (request?.isForMainFrame == true) {
      onPageLoadError(
        request.url?.toString().orEmpty(),
        error?.description?.toString().orEmpty().ifBlank { "Ağ bağlantı hatası" },
      )
    }
  }

  private fun injectShieldScript(view: WebView?) {
    view ?: return
    val script =
      AdShieldEngine.buildAntiPopupScript(
        activeBaseDomain = getActiveBaseDomain(),
        shieldEnabled = isShieldEnabled(),
        cosmeticHideEnabled = isCosmeticHideEnabled(),
      )
    view.evaluateJavascript(script, null)
  }
}
