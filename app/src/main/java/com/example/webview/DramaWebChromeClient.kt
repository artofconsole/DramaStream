package com.example.webview

import android.os.Message
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import com.example.data.DomainConfig

class DramaWebChromeClient(
  private val getActiveBaseDomain: () -> String,
  private val isShieldEnabled: () -> Boolean,
  private val onProgressChangedCallback: (Int) -> Unit,
  private val onTitleChangedCallback: (String?) -> Unit,
  private val onPopupBlocked: (reason: String, host: String) -> Unit,
  private val onEnterFullscreen: (View, CustomViewCallback) -> Unit,
  private val onExitFullscreen: () -> Unit,
) : WebChromeClient() {

  override fun onProgressChanged(view: WebView?, newProgress: Int) {
    super.onProgressChanged(view, newProgress)
    onProgressChangedCallback(newProgress)
  }

  override fun onReceivedTitle(view: WebView?, title: String?) {
    super.onReceivedTitle(view, title)
    onTitleChangedCallback(title)
  }

  override fun onCreateWindow(
    view: WebView?,
    isDialog: Boolean,
    isUserGesture: Boolean,
    resultMsg: Message?,
  ): Boolean {
    // Inspect the hit test result if user tapped an anchor with target="_blank".
    val hitUrl = view?.hitTestResult?.extra
    val hitHost = DomainConfig.extractHost(hitUrl)
    val baseDomain = getActiveBaseDomain()

    if (
      !hitUrl.isNullOrBlank() &&
        DomainConfig.isSameOrSubdomain(hitHost, baseDomain) &&
        !AdShieldEngine.hasAdUrlPattern(hitUrl)
    ) {
      // Keep legitimate same-domain links inside the single WebView instead of spawning a tab.
      view.loadUrl(hitUrl)
      return false
    }

    // Block all popups, window.open(), and off-domain new-tab requests.
    val blockedHost = hitHost ?: if (isDialog) "popup-dialog" else "new-tab"
    if (isShieldEnabled()) {
      onPopupBlocked("Yeni sekme / açılır pencere engellendi", blockedHost)
    } else if (!hitUrl.isNullOrBlank()) {
      view.loadUrl(hitUrl)
    }
    return false
  }

  override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
    if (view != null && callback != null) {
      onEnterFullscreen(view, callback)
    }
  }

  override fun onHideCustomView() {
    onExitFullscreen()
  }
}
