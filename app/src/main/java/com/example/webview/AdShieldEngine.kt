package com.example.webview

import com.example.data.DomainConfig
import java.util.Locale

sealed interface GuardDecision {
  data object Allow : GuardDecision

  data class Block(val reason: String, val targetHost: String) : GuardDecision
}

object AdShieldEngine {

  private val BLOCKED_SCHEMES =
    setOf("intent", "market", "tel", "sms", "whatsapp", "tg", "viber", "line", "itms-apps")

  private val KNOWN_AD_AND_TRACKER_HOSTS =
    setOf(
      "doubleclick.net",
      "googlesyndication.com",
      "googleadservices.com",
      "adservice.google.com",
      "googletagmanager.com",
      "google-analytics.com",
      "analytics.google.com",
      "popads.net",
      "popcash.net",
      "propellerads.com",
      "propellerclick.com",
      "monetag.com",
      "adsterra.com",
      "adsterratools.com",
      "effectivegatecpm.com",
      "highperformanceformat.com",
      "topcreativeformat.com",
      "profitablegatecpm.com",
      "exoclick.com",
      "exosrv.com",
      "realsrv.com",
      "tsyndicate.com",
      "juicyads.com",
      "admaven.com",
      "hilltopads.net",
      "onclickalgo.com",
      "onclickmax.com",
      "onclasrv.com",
      "acscdn.com",
      "mgid.com",
      "taboola.com",
      "outbrain.com",
      "clksite.com",
      "clkmon.com",
      "histats.com",
      "whos.amung.us",
      "yandex.ru",
      "mc.yandex.ru",
      "facebook.net",
      "connect.facebook.net",
      "criteo.com",
      "pubmatic.com",
      "rubiconproject.com",
      "openx.net",
      "adnxs.com",
      "smartadserver.com",
      "trafficjunky.net",
      "trafficstars.com",
      "clickadu.com",
      "adcash.com",
      "popmyads.com",
      "zeroredirect1.com",
      "betterbannerscloud.com",
      "1xbet.com",
      "mostbet.com",
      "betwinner.com",
      "melbet.com",
      "pin-up.casino",
      "shorte.st",
      "adf.ly",
      "linkvertise.com",
    )

  private val AD_HOST_PREFIXES =
    listOf("ads.", "ad.", "adserver.", "pop.", "popup.", "clk.", "track.", "tracker.", "banner.")

  private val AD_HOST_KEYWORDS =
    listOf(
      "popads",
      "popcash",
      "propeller",
      "adsterra",
      "monetag",
      "exoclick",
      "clickadu",
      "admaven",
      "onclick",
      "popunder",
      "reklam",
      "doubleclick",
      "googlesyndication",
      "betting",
      "casino",
      "1xbet",
      "mostbet",
    )

  private val AD_URL_PATH_KEYWORDS =
    listOf(
      "/afu.php",
      "/popunder",
      "/pop.js",
      "/popup",
      "/adclick",
      "/pagead/",
      "/ads/iframe",
      "/vast.xml",
      "/vpaid",
      "/click.php",
      "/redirect.php",
      "zoneid=",
      "popunder",
    )

  private val MEDIA_EXTENSIONS =
    listOf(".m3u8", ".mp4", ".m4s", ".ts", ".mpd", ".webm", ".vtt", ".srt", ".aac", ".mp3", ".key")

  private val PLAYER_LIBRARY_TOKENS =
    listOf("jwplayer", "plyr", "videojs", "video-js", "hls.js", "dash.all", "clappr", "fluidplayer")

  private val SAFE_EMBED_DOMAINS =
    setOf(
      "ok.ru",
      "vk.com",
      "vkvideo.ru",
      "mail.ru",
      "my.mail.ru",
      "dailymotion.com",
      "dai.ly",
      "vimeo.com",
      "youtube.com",
      "youtube-nocookie.com",
      "youtu.be",
      "sibnet.ru",
      "vidmoly.to",
      "vidmoly.me",
      "vidmoly.net",
      "streamtape.com",
      "streamtape.to",
      "voe.sx",
      "filemoon.sx",
      "filemoon.to",
      "dood.watch",
      "dood.to",
      "dood.so",
      "doodstream.com",
      "d000d.com",
      "uqload.to",
      "uqload.io",
      "uqload.com",
      "mp4upload.com",
      "mixdrop.co",
      "mixdrop.ag",
      "upstream.to",
      "drive.google.com",
      "rutube.ru",
      "pixeldrain.com",
      "twitch.tv",
    )

  fun isBlockedScheme(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val scheme = url.substringBefore(':', "").lowercase(Locale.ROOT)
    return scheme in BLOCKED_SCHEMES
  }

  fun isMediaAssetUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase(Locale.ROOT)
    if (lower.startsWith("blob:") || lower.startsWith("data:")) return true
    val cleanPath = lower.substringBefore('?').substringBefore('#')
    return MEDIA_EXTENSIONS.any { cleanPath.endsWith(it) }
  }

  fun isDirectPlayableStreamUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase(Locale.ROOT)
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    val host = DomainConfig.extractHost(lower)
    if (isKnownAdOrTrackerHost(host) || hasAdUrlPattern(lower)) return false
    val cleanPath = lower.substringBefore('?').substringBefore('#')
    if (
      cleanPath.endsWith(".ts") ||
        cleanPath.endsWith(".m4s") ||
        cleanPath.endsWith(".vtt") ||
        cleanPath.endsWith(".srt")
    ) {
      return false
    }
    return cleanPath.endsWith(".m3u8") ||
      cleanPath.endsWith(".mp4") ||
      cleanPath.endsWith(".webm") ||
      cleanPath.endsWith(".m4v") ||
      cleanPath.endsWith(".mov") ||
      lower.contains("mime=video/mp4") ||
      lower.contains("mime=video%2fmp4") ||
      lower.contains("mime=application/x-mpegurl") ||
      lower.contains("mime=application/vnd.apple.mpegurl")
  }

  fun isVideoRequestHeaders(url: String?, headers: Map<String, String>?): Boolean {
    if (url.isNullOrBlank() || headers.isNullOrEmpty()) return false
    val lower = url.lowercase(Locale.ROOT)
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    val host = DomainConfig.extractHost(lower)
    if (isKnownAdOrTrackerHost(host) || hasAdUrlPattern(lower)) return false
    val cleanPath = lower.substringBefore('?').substringBefore('#')
    val nonStreamExts =
      listOf(
        ".ts",
        ".m4s",
        ".aac",
        ".mp3",
        ".vtt",
        ".srt",
        ".jpg",
        ".jpeg",
        ".png",
        ".gif",
        ".webp",
        ".svg",
        ".woff",
        ".woff2",
        ".css",
        ".js",
        ".json",
      )
    if (nonStreamExts.any { cleanPath.endsWith(it) }) return false
    val fetchDest =
      headers.entries.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }?.value
    if (fetchDest.equals("video", ignoreCase = true)) return true
    val accept = headers.entries.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value
    return accept?.contains("video/", ignoreCase = true) == true
  }

  fun isPlayerLibraryUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase(Locale.ROOT)
    return PLAYER_LIBRARY_TOKENS.any { lower.contains(it) }
  }

  fun isKnownVideoEmbedHost(host: String?): Boolean {
    val clean = host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return false
    return SAFE_EMBED_DOMAINS.any { embed -> clean == embed || clean.endsWith(".$embed") }
  }

  fun isKnownAdOrTrackerHost(host: String?): Boolean {
    val clean = host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return false
    if (isKnownVideoEmbedHost(clean)) return false
    if (KNOWN_AD_AND_TRACKER_HOSTS.any { ad -> clean == ad || clean.endsWith(".$ad") }) {
      return true
    }
    if (AD_HOST_PREFIXES.any { clean.startsWith(it) }) return true
    return AD_HOST_KEYWORDS.any { clean.contains(it) }
  }

  fun hasAdUrlPattern(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase(Locale.ROOT)
    return AD_URL_PATH_KEYWORDS.any { lower.contains(it) }
  }

  fun evaluateNavigation(
    targetUrl: String?,
    activeBaseDomain: String,
    isMainFrame: Boolean,
    shieldEnabled: Boolean,
  ): GuardDecision {
    if (targetUrl.isNullOrBlank()) {
      return GuardDecision.Block("Boş yönlendirme hedefi", "bilinmiyor")
    }
    val lower = targetUrl.lowercase(Locale.ROOT)
    if (isBlockedScheme(lower)) {
      val scheme = lower.substringBefore(':')
      return GuardDecision.Block("Harici uygulama açılışı engellendi ($scheme://)", scheme)
    }
    if (lower.startsWith("blob:") || lower.startsWith("data:")) {
      return GuardDecision.Allow
    }
    if (lower == "about:blank" || lower == "about:srcdoc") {
      return if (isMainFrame) {
        GuardDecision.Block("Boş açılır pencere yönlendirmesi engellendi", "about:blank")
      } else {
        GuardDecision.Allow
      }
    }

    val host = DomainConfig.extractHost(targetUrl) ?: "bilinmiyor"
    val isBaseDomain = DomainConfig.isSameOrSubdomain(host, activeBaseDomain)

    if (!shieldEnabled) {
      return GuardDecision.Allow
    }

    if (isKnownAdOrTrackerHost(host) || (!isBaseDomain && hasAdUrlPattern(targetUrl))) {
      return GuardDecision.Block("Reklam/izleyici alan adı engellendi", host)
    }

    if (isBaseDomain) {
      val pathOnly = targetUrl.substringBefore('?').substringBefore('#')
      if (hasAdUrlPattern(pathOnly)) {
        return GuardDecision.Block("Reklam yönlendirme yolu engellendi", host)
      }
      return GuardDecision.Allow
    }

    // Off-domain navigation handling:
    // Allow embedded video players inside iframes/subframes, while anchoring main-frame
    // browsing strictly to the active base domain to block fallback same-tab ad redirects.
    return if (!isMainFrame) {
      GuardDecision.Allow
    } else {
      GuardDecision.Block("Site dışı yönlendirme engellendi", host)
    }
  }

  fun evaluateSubresource(
    requestUrl: String?,
    activeBaseDomain: String,
    shieldEnabled: Boolean,
  ): GuardDecision {
    if (!shieldEnabled || requestUrl.isNullOrBlank()) return GuardDecision.Allow
    if (isMediaAssetUrl(requestUrl) || isPlayerLibraryUrl(requestUrl)) {
      return GuardDecision.Allow
    }
    val host = DomainConfig.extractHost(requestUrl) ?: return GuardDecision.Allow
    if (DomainConfig.isSameOrSubdomain(host, activeBaseDomain)) {
      return GuardDecision.Allow
    }
    return if (isKnownAdOrTrackerHost(host) || hasAdUrlPattern(requestUrl)) {
      GuardDecision.Block("Reklam/izleyici betiği engellendi", host)
    } else {
      GuardDecision.Allow
    }
  }

  fun buildAntiPopupScript(
    activeBaseDomain: String,
    shieldEnabled: Boolean,
    cosmeticHideEnabled: Boolean,
  ): String {
    if (!shieldEnabled) {
      return """
        (function() {
          var existingCss = document.getElementById('dramastream-shield-css');
          if (existingCss) existingCss.remove();
        })();
      """
        .trimIndent()
    }

    val baseHost = (DomainConfig.extractHost(activeBaseDomain) ?: "dramadizilerim1.com")
      .replace("'", "")
    val cssBlock =
      if (cosmeticHideEnabled) {
        """
        var cssId = 'dramastream-shield-css';
        if (!document.getElementById(cssId) && document.head) {
          var style = document.createElement('style');
          style.id = cssId;
          style.textContent = [
            'ins.adsbygoogle, [id^="google_ads_"], [id*="adsterra"], [class*="popunder"],',
            '.reklam-alan, .reklam_alani, #reklam, .ads-banner, .ad-banner, .ad-slot,',
            'iframe[src*="doubleclick"], iframe[src*="googlesyndication"],',
            'iframe[src*="adsterra"], iframe[src*="exoclick"], iframe[src*="propeller"],',
            'iframe[src*="popads"], iframe[src*="popcash"]',
            '{ display: none !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important; }'
          ].join(' ');
          document.head.appendChild(style);
        }
        """
          .trimIndent()
      } else {
        ""
      }

    return """
      (function() {
        var BASE_HOST = '$baseHost';
        function isSameBaseHost(urlStr) {
          if (!urlStr || urlStr.startsWith('/') || urlStr.startsWith('#') || urlStr.startsWith('?')) return true;
          try {
            var u = new URL(urlStr, window.location.href);
            var h = (u.hostname || '').toLowerCase().replace(/^www\./, '');
            return h === BASE_HOST || h.endsWith('.' + BASE_HOST);
          } catch (e) {
            return false;
          }
        }
        function reportBlocked(target, kind) {
          try {
            if (window.DramaShieldBridge && window.DramaShieldBridge.onBlocked) {
              window.DramaShieldBridge.onBlocked(String(target || 'popup'), String(kind || 'popup'));
            }
          } catch (e) {}
        }

        if (!window.__dramaShieldInstalled) {
          window.__dramaShieldInstalled = true;

          // 1. Block window.open popups cleanly without throwing errors
          var noopWin = {
            closed: true,
            close: function(){},
            focus: function(){},
            blur: function(){},
            postMessage: function(){},
            location: { href: '' }
          };
          window.open = function(url) {
            reportBlocked(url || 'window.open', 'window.open');
            return noopWin;
          };

          // 2. Capture clicks on target="_blank" or external ad links
          document.addEventListener('click', function(e) {
            var el = e.target;
            while (el && el.tagName !== 'A') {
              el = el.parentElement;
            }
            if (!el) return;
            var href = el.getAttribute('href') || '';
            var target = (el.getAttribute('target') || '').toLowerCase();
            if (!href || href === '#' || href.startsWith('javascript:')) return;

            if (!isSameBaseHost(href)) {
              e.preventDefault();
              e.stopPropagation();
              e.stopImmediatePropagation();
              reportBlocked(href, target === '_blank' ? 'target=_blank popup' : 'external link');
              return false;
            }
            if (target === '_blank') {
              el.removeAttribute('target');
            }
          }, true);

          // 3. Neutralize invisible full-screen clickjacking overlays while sparing video players & search/nav UI
          function sweepOverlays() {
            try {
              var vw = window.innerWidth || document.documentElement.clientWidth || 360;
              var vh = window.innerHeight || document.documentElement.clientHeight || 640;
              var nodes = document.querySelectorAll('body > div, body > a, body > ins, body > section');
              for (var i = 0; i < nodes.length; i++) {
                var n = nodes[i];
                if (!n) continue;
                if (n.matches && n.matches('form, nav, header, [role="search"], [role="dialog"]')) continue;
                if (n.querySelector('video, iframe, input, textarea, select, form, button, nav, [role="search"], [role="dialog"], .jwplayer, .plyr, .video-js')) continue;
                var cs = window.getComputedStyle(n);
                if (cs.position !== 'fixed' && cs.position !== 'absolute') continue;
                var z = parseInt(cs.zIndex || '0', 10);
                if (isNaN(z) || z < 500) continue;
                var rect = n.getBoundingClientRect();
                var coversScreen = rect.width >= vw * 0.72 && rect.height >= vh * 0.72;
                if (!coversScreen) continue;
                var isInvisible = cs.opacity === '0' ||
                  cs.backgroundColor === 'rgba(0, 0, 0, 0)' ||
                  cs.backgroundColor === 'transparent';
                var noText = (n.innerText || '').trim().length === 0;
                if (isInvisible && noText) {
                  n.style.setProperty('display', 'none', 'important');
                  n.style.setProperty('pointer-events', 'none', 'important');
                  reportBlocked(n.getAttribute('href') || 'overlay-trap', 'overlay');
                }
              }
            } catch (e) {}
          }

          sweepOverlays();
          setTimeout(sweepOverlays, 800);
          setTimeout(sweepOverlays, 2200);
          if (window.MutationObserver && document.body) {
            var timer = null;
            new MutationObserver(function() {
              if (timer) clearTimeout(timer);
              timer = setTimeout(sweepOverlays, 450);
            }).observe(document.body, { childList: true, subtree: true });
          }
        }

        $cssBlock
      })();
    """
      .trimIndent()
  }

  fun buildSiteSearchScript(query: String): String {
    val escaped =
      query
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\"", "\\\"")
        .replace("\n", " ")
        .replace("\r", " ")

    return """
      (function() {
        var q = '$escaped';
        var INPUT_SELECTORS = [
          'input[type="search"]',
          'input[name="s"]',
          'input[name="q"]',
          'input[name="search"]',
          'input[name="arama"]',
          'input[name="keyword"]',
          'input[name="query"]',
          'input[placeholder*="ara" i]',
          'input[placeholder*="search" i]',
          'input[aria-label*="ara" i]',
          'input[aria-label*="search" i]',
          'form[role="search"] input',
          '.search input',
          '#search input'
        ].join(', ');

        function isVisible(el) {
          if (!el) return false;
          var r = el.getBoundingClientRect();
          var cs = window.getComputedStyle(el);
          return r.width > 0 && r.height > 0 && cs.display !== 'none' && cs.visibility !== 'hidden';
        }

        function findInput(requireVisible) {
          var candidates = document.querySelectorAll(INPUT_SELECTORS);
          for (var i = 0; i < candidates.length; i++) {
            var c = candidates[i];
            if (c.disabled || c.type === 'hidden') continue;
            if (!requireVisible || isVisible(c)) return c;
          }
          return null;
        }

        function submitInput(input) {
          try {
            input.focus();
            var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
            if (setter) {
              setter.call(input, q);
            } else {
              input.value = q;
            }
            input.dispatchEvent(new Event('input', { bubbles: true }));
            input.dispatchEvent(new Event('change', { bubbles: true }));

            var form = input.form || input.closest('form');
            if (form) {
              var submitBtn = form.querySelector('button[type="submit"], input[type="submit"], button:not([type="button"])');
              if (form.requestSubmit) {
                if (submitBtn) form.requestSubmit(submitBtn);
                else form.requestSubmit();
                return true;
              } else if (submitBtn) {
                submitBtn.click();
                return true;
              } else {
                form.submit();
                return true;
              }
            }

            var enterDown = new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true });
            var enterPress = new KeyboardEvent('keypress', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true });
            var enterUp = new KeyboardEvent('keyup', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true });
            input.dispatchEvent(enterDown);
            input.dispatchEvent(enterPress);
            input.dispatchEvent(enterUp);

            var container = input.parentElement;
            if (container) {
              var nearbyBtn = container.querySelector('button, [role="button"]');
              if (nearbyBtn) nearbyBtn.click();
            }
            return true;
          } catch (e) {
            return false;
          }
        }

        var immediate = findInput(true);
        if (immediate && submitInput(immediate)) {
          return 'SUBMITTED';
        }

        // Try revealing hidden header/drawer search input via search icon/button
        var toggles = document.querySelectorAll(
          'button[aria-label*="ara" i], button[aria-label*="search" i], a[aria-label*="ara" i], [class*="search-toggle"], [class*="search-btn"], [class*="search-icon"], [class*="arama"], a[href="#search"]'
        );
        for (var j = 0; j < toggles.length; j++) {
          if (isVisible(toggles[j])) {
            toggles[j].click();
            break;
          }
        }

        setTimeout(function() {
          var revealed = findInput(true) || findInput(false);
          if (revealed && submitInput(revealed)) {
            return;
          }
          try {
            if (window.DramaShieldBridge && window.DramaShieldBridge.onSearchFallback) {
              window.DramaShieldBridge.onSearchFallback(q);
            }
          } catch (e) {}
        }, 280);

        return 'DEFERRED';
      })();
    """
      .trimIndent()
  }

  fun buildExtractEpisodePlaylistScript(activeBaseDomain: String): String {
    val baseHost = (DomainConfig.extractHost(activeBaseDomain) ?: "dramadizilerim1.com")
      .replace("'", "")
    return """
      (function() {
        var BASE_HOST = '$baseHost';
        function normUrl(u) {
          try {
            var parsed = new URL(u, window.location.href);
            return parsed.origin + parsed.pathname.replace(/\/+$/, '') + parsed.search;
          } catch (e) {
            return '';
          }
        }
        function isSameHost(u) {
          try {
            var h = new URL(u, window.location.href).hostname.toLowerCase().replace(/^www\./, '');
            return h === BASE_HOST || h.endsWith('.' + BASE_HOST);
          } catch (e) {
            return false;
          }
        }

        var currentNorm = normUrl(window.location.href);
        var h1 = document.querySelector('h1');
        var seriesTitle = (h1 && h1.innerText ? h1.innerText.trim() : '') || document.title || BASE_HOST;

        var directVideoUrl = '';
        function readVideoSrcFromDoc(doc, baseHref) {
          if (!doc) return '';
          var v = doc.querySelector('video');
          if (v) {
            var s = v.currentSrc || v.getAttribute('src') || '';
            if (!s) {
              var sNode = v.querySelector('source[src]');
              if (sNode) s = sNode.getAttribute('src') || '';
            }
            if (s && !s.startsWith('blob:') && !s.startsWith('data:')) {
              try {
                var absS = new URL(s, baseHref).href;
                if (absS.startsWith('http://') || absS.startsWith('https://')) return absS;
              } catch (e) {}
            }
          }
          return '';
        }
        directVideoUrl = readVideoSrcFromDoc(document, window.location.href);
        if (!directVideoUrl) {
          var frms = document.querySelectorAll('iframe');
          for (var fi = 0; fi < frms.length; fi++) {
            try {
              var idoc = frms[fi].contentDocument;
              directVideoUrl = readVideoSrcFromDoc(idoc, frms[fi].src || window.location.href);
              if (directVideoUrl) break;
            } catch (e) {}
          }
        }

        var selectorPriority = [
          '.episodes a[href], .episode-list a[href], .bolumler a[href], .bolum-listesi a[href]',
          '.parts a[href], .playlist a[href], #episodes a[href], [class*="episode"] a[href], [class*="bolum"] a[href]'
        ].join(', ');

        var seen = {};
        var list = [];

        function addAnchor(a) {
          if (!a) return;
          var rawHref = a.getAttribute('href') || '';
          if (!rawHref || rawHref === '#' || rawHref.startsWith('javascript:')) return;
          var abs = '';
          try { abs = new URL(rawHref, window.location.href).href; } catch (e) { return; }
          if (!isSameHost(abs)) return;
          var n = normUrl(abs);
          if (!n || seen[n]) return;
          var text = (a.innerText || a.getAttribute('title') || '').replace(/\s+/g, ' ').trim();
          if (!text) text = abs.split('/').filter(Boolean).pop() || 'Bölüm';
          seen[n] = true;
          list.push({ title: text, url: abs, norm: n });
        }

        var containerLinks = document.querySelectorAll(selectorPriority);
        for (var i = 0; i < containerLinks.length; i++) {
          addAnchor(containerLinks[i]);
        }

        if (list.length <= 1) {
          var allLinks = document.querySelectorAll('a[href]');
          var epRegex = /(bolum|bölüm|episode|ep[-_ ]?\d+|part[-_ ]?\d+|sonraki|önceki|onceki|next|prev)/i;
          for (var j = 0; j < allLinks.length; j++) {
            var a = allLinks[j];
            var href = a.getAttribute('href') || '';
            var txt = (a.innerText || '').trim();
            if (epRegex.test(href) || epRegex.test(txt)) {
              addAnchor(a);
            }
          }
        }

        if (!seen[currentNorm]) {
          list.unshift({ title: seriesTitle, url: window.location.href, norm: currentNorm });
        }

        // Extract numeric episode hints to sort ascending (1 -> 2 -> 3) if listed descending
        function extractNum(item) {
          var m = (item.title + ' ' + item.url).match(/(\d+)/);
          return m ? parseInt(m[1], 10) : -1;
        }
        if (list.length >= 3) {
          var firstNum = extractNum(list[0]);
          var lastNum = extractNum(list[list.length - 1]);
          if (firstNum > 0 && lastNum > 0 && firstNum > lastNum) {
            list.reverse();
          }
        }

        var cleanEpisodes = [];
        for (var k = 0; k < list.length; k++) {
          cleanEpisodes.push({ title: list[k].title, url: list[k].url });
        }

        return JSON.stringify({
          seriesTitle: seriesTitle,
          currentUrl: window.location.href,
          directVideoUrl: directVideoUrl,
          episodes: cleanEpisodes
        });
      })();
    """
      .trimIndent()
  }

  fun buildVerticalFocusScript(): String {
    return """
      (function() {
        var cssId = 'dramastream-vertical-focus';
        if (!document.getElementById(cssId) && document.head) {
          var s = document.createElement('style');
          s.id = cssId;
          s.textContent = [
            'html, body { background: #000000 !important; margin: 0 !important; padding: 0 !important; overflow-x: hidden !important; }',
            'header, footer, nav, aside, .sidebar, #sidebar, .comments, #comments, .comment-respond, .related-posts,',
            '[class*="comment"], [class*="yorum"], [class*="begen"], [class*="reaction"], [class*="share"], [class*="paylas"],',
            '[class*="episode-nav"], [class*="bolum-nav"], [class*="prev-next"], [class*="onceki"], [class*="sonraki"]',
            '{ display: none !important; }',
            'video { max-width: 100vw !important; max-height: 100vh !important; width: 100% !important; object-fit: contain !important; background: #000 !important; }'
          ].join(' ');
          document.head.appendChild(s);
        }

        function reportStream(rawUrl, baseHref) {
          try {
            if (!rawUrl || rawUrl.startsWith('blob:') || rawUrl.startsWith('data:')) return;
            var abs = new URL(rawUrl, baseHref || window.location.href).href;
            if ((abs.startsWith('http://') || abs.startsWith('https://')) &&
                window.DramaShieldBridge && window.DramaShieldBridge.onVideoStreamFound) {
              window.DramaShieldBridge.onVideoStreamFound(window.location.href, abs);
            }
          } catch (e) {}
        }

        function isPlayableHint(u) {
          if (!u) return false;
          var l = String(u).toLowerCase();
          if (l.indexOf('subtitle') !== -1 || l.indexOf('caption') !== -1 || l.indexOf('thumb') !== -1 || l.indexOf('sprite') !== -1) {
            return false;
          }
          return l.indexOf('.m3u8') !== -1 || l.indexOf('.mp4') !== -1 || l.indexOf('.webm') !== -1 ||
            l.indexOf('mime=video') !== -1 || l.indexOf('mpegurl') !== -1;
        }

        if (!window.__dramaStreamHooksInstalled) {
          window.__dramaStreamHooksInstalled = true;
          try {
            var origFetch = window.fetch;
            if (typeof origFetch === 'function') {
              window.fetch = function(input) {
                try {
                  var u = typeof input === 'string' ? input : (input && input.url);
                  if (isPlayableHint(u)) reportStream(u, window.location.href);
                } catch (e) {}
                return origFetch.apply(this, arguments);
              };
            }
          } catch (e) {}

          try {
            var origXhrOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url) {
              try {
                if (isPlayableHint(url)) reportStream(url, window.location.href);
              } catch (e) {}
              return origXhrOpen.apply(this, arguments);
            };
          } catch (e) {}
        }

        var clickedPlayOnce = false;
        function inspectDoc(doc, baseHref) {
          if (!doc) return false;
          var foundVideo = false;
          var videos = doc.querySelectorAll('video');
          for (var i = 0; i < videos.length; i++) {
            var v = videos[i];
            foundVideo = true;
            if (!v.__dramaHooked) {
              v.__dramaHooked = true;
              var notify = function(el) {
                var src = el.currentSrc || el.getAttribute('src') || '';
                if (!src) {
                  var sNode = el.querySelector('source[src]');
                  if (sNode) src = sNode.getAttribute('src') || '';
                }
                if (src) reportStream(src, baseHref);
              };
              v.addEventListener('loadedmetadata', function() { notify(this); });
              v.addEventListener('canplay', function() { notify(this); });
              v.addEventListener('play', function() { notify(this); });
            }
            var srcNow = v.currentSrc || v.getAttribute('src') || '';
            if (!srcNow) {
              var sn = v.querySelector('source[src]');
              if (sn) srcNow = sn.getAttribute('src') || '';
            }
            if (srcNow) reportStream(srcNow, baseHref);
            if (v.paused && !clickedPlayOnce) {
              try { v.play().catch(function(){}); } catch (e) {}
            }
            if (i === 0) {
              try { v.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
            }
          }

          if (!clickedPlayOnce) {
            var playButtons = doc.querySelectorAll(
              '.plyr__control--overlaid, .vjs-big-play-button, .jw-icon-display, .ytp-large-play-button, [class*="play-btn"], [class*="playBtn"], [class*="play-button"], [class*="playButton"], button[aria-label*="oynat" i], button[aria-label*="play" i], [role="button"][aria-label*="play" i], [role="button"][aria-label*="oynat" i]'
            );
            for (var p = 0; p < playButtons.length; p++) {
              var pb = playButtons[p];
              var r = pb.getBoundingClientRect();
              if (r.width > 16 && r.height > 16) {
                clickedPlayOnce = true;
                try { pb.click(); } catch (e) {}
                break;
              }
            }
          }
          return foundVideo;
        }

        function scanVideo() {
          try {
            if (window.performance && window.performance.getEntriesByType) {
              var entries = window.performance.getEntriesByType('resource');
              for (var ei = 0; ei < entries.length; ei++) {
                if (entries[ei] && isPlayableHint(entries[ei].name)) {
                  reportStream(entries[ei].name, window.location.href);
                }
              }
            }

            var found = inspectDoc(document, window.location.href);
            var iframes = document.querySelectorAll('iframe[src]');
            for (var fi = 0; fi < iframes.length; fi++) {
              try {
                if (inspectDoc(iframes[fi].contentDocument, iframes[fi].src || window.location.href)) {
                  found = true;
                }
              } catch (e) {}
              if (!found && fi === 0) {
                try { iframes[fi].scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
              }
            }
          } catch (e) {}
        }

        scanVideo();
        setTimeout(scanVideo, 500);
        setTimeout(scanVideo, 1200);
        setTimeout(scanVideo, 2400);
        if (window.MutationObserver && document.body && !window.__dramaVideoObserver) {
          var obsTimer = null;
          window.__dramaVideoObserver = new MutationObserver(function() {
            if (obsTimer) clearTimeout(obsTimer);
            obsTimer = setTimeout(scanVideo, 350);
          });
          window.__dramaVideoObserver.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] });
        }
      })();
    """
      .trimIndent()
  }

  fun buildDetectEpisodePlayerScript(activeBaseDomain: String): String {
    val baseHost = (DomainConfig.extractHost(activeBaseDomain) ?: "dramadizilerim1.com")
      .replace("'", "")
    return """
      (function() {
        try {
          var host = (window.location.hostname || '').toLowerCase().replace(/^www\./, '');
          var BASE_HOST = '$baseHost';
          if (!(host === BASE_HOST || host.endsWith('.' + BASE_HOST))) return 'NONE';

          var path = (window.location.pathname || '/').replace(/\/+$/, '');
          var search = window.location.search || '';
          if (path === '' || path === '/') return 'NONE';
          if (/[?&](s|q|search|arama)=/i.test(search)) return 'NONE';
          if (/^\/(arama|search|kategori|category|tag|etiket|iletisim|hakkimizda|gizlilik)/i.test(path)) return 'NONE';

          var video = document.querySelector('video');
          if (video) {
            var vr = video.getBoundingClientRect();
            var vSrc = video.currentSrc || video.getAttribute('src') || '';
            var hasSrcNode = !!video.querySelector('source[src]');
            if ((vr.width >= 160 && vr.height >= 90) || vSrc || hasSrcNode) {
              return 'READY';
            }
          }

          var iframes = document.querySelectorAll('iframe[src]');
          for (var i = 0; i < iframes.length; i++) {
            var ifr = iframes[i];
            var src = (ifr.getAttribute('src') || '').toLowerCase();
            if (!src || src === 'about:blank') continue;
            if (/(doubleclick|googlesyndication|adsterra|exoclick|propeller|popads|popcash|reklam)/.test(src)) continue;
            var r = ifr.getBoundingClientRect();
            if (r.width >= 180 && r.height >= 100) {
              return 'READY';
            }
          }

          return 'NONE';
        } catch (e) {
          return 'NONE';
        }
      })();
    """
      .trimIndent()
  }

  fun isCandidateEpisodeUrl(url: String?, baseDomain: String): Boolean {
    if (url.isNullOrBlank()) return false
    val host = DomainConfig.extractHost(url) ?: return false
    if (!DomainConfig.isSameOrSubdomain(host, baseDomain)) return false
    return try {
      val uri = java.net.URI(url)
      val path = uri.path?.trimEnd('/').orEmpty()
      val query = uri.rawQuery.orEmpty()
      if (path.isEmpty()) return false
      if (
        query.contains("s=", ignoreCase = true) ||
          query.contains("q=", ignoreCase = true) ||
          query.contains("arama=", ignoreCase = true) ||
          query.contains("search=", ignoreCase = true)
      ) {
        return false
      }
      val lowerPath = path.lowercase(Locale.ROOT)
      val nonEpisodePrefixes =
        listOf("/arama", "/search", "/kategori", "/category", "/tag", "/etiket", "/iletisim", "/hakkimizda", "/gizlilik")
      if (nonEpisodePrefixes.any { lowerPath == it || lowerPath.startsWith("$it/") }) {
        return false
      }
      true
    } catch (_: Exception) {
      false
    }
  }

  fun buildPauseBackgroundMediaScript(): String =
    """
      (function() {
        try {
          window.__dramaBgPaused = true;
          if (!window.__dramaBgPlayGuard) {
            window.__dramaBgPlayGuard = true;
            document.addEventListener('play', function(e) {
              if (window.__dramaBgPaused && e.target && typeof e.target.pause === 'function') {
                try { e.target.muted = true; e.target.pause(); } catch (err) {}
              }
            }, true);
          }
          var media = document.querySelectorAll('video, audio');
          for (var i = 0; i < media.length; i++) {
            try {
              media[i].muted = true;
              if (typeof media[i].pause === 'function') media[i].pause();
            } catch (err) {}
          }
          var iframes = document.querySelectorAll('iframe');
          for (var j = 0; j < iframes.length; j++) {
            var ifr = iframes[j];
            var src = ifr.getAttribute('src') || '';
            if (src && src !== 'about:blank' && !ifr.dataset.dramaBgSrc) {
              ifr.dataset.dramaBgSrc = src;
              ifr.setAttribute('src', 'about:blank');
            }
          }
        } catch (e) {}
      })();
    """
      .trimIndent()

  fun buildResumeBackgroundMediaScript(): String =
    """
      (function() {
        try {
          window.__dramaBgPaused = false;
          var media = document.querySelectorAll('video, audio');
          for (var i = 0; i < media.length; i++) {
            try { media[i].muted = false; } catch (err) {}
          }
          var iframes = document.querySelectorAll('iframe[data-drama-bg-src]');
          for (var j = 0; j < iframes.length; j++) {
            var ifr = iframes[j];
            var orig = ifr.dataset.dramaBgSrc;
            if (orig) {
              ifr.setAttribute('src', orig);
              delete ifr.dataset.dramaBgSrc;
            }
          }
        } catch (e) {}
      })();
    """
      .trimIndent()
}
