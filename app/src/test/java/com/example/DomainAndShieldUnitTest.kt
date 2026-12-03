package com.example

import com.example.data.DomainConfig
import com.example.data.DomainErrorReason
import com.example.data.DomainValidationResult
import com.example.webview.AdShieldEngine
import com.example.webview.GuardDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainAndShieldUnitTest {

  @Test
  fun normalizeInput_addsHttpsAndTrimsTrailingSlashes() {
    assertEquals(
      "https://dramadizilerim1.com",
      DomainConfig.normalizeInput("dramadizilerim1.com///"),
    )
    assertEquals(
      "https://dramadizilerim2.com",
      DomainConfig.normalizeInput("  HTTPS://DramaDizilerim2.com/ "),
    )
    assertEquals(
      "http://mirror.dramadizilerim1.com",
      DomainConfig.normalizeInput("http://mirror.dramadizilerim1.com/"),
    )
  }

  @Test
  fun validate_rejectsEmptyAndMalformedUrls() {
    val emptyResult = DomainConfig.validate("   ")
    assertTrue(emptyResult is DomainValidationResult.Invalid)
    assertEquals(DomainErrorReason.EMPTY, (emptyResult as DomainValidationResult.Invalid).reason)

    val invalidScheme = DomainConfig.validate("ftp://dramadizilerim1.com")
    assertTrue(invalidScheme is DomainValidationResult.Invalid)

    val missingTld = DomainConfig.validate("notadomain")
    assertTrue(missingTld is DomainValidationResult.Invalid)

    val valid = DomainConfig.validate("dramadizilerim3.com/")
    assertTrue(valid is DomainValidationResult.Valid)
    assertEquals("https://dramadizilerim3.com", (valid as DomainValidationResult.Valid).normalizedUrl)
  }

  @Test
  fun searchUrl_usesActiveBaseDomain() {
    assertEquals(
      "https://custom-mirror.org/?s=ask+laftan+anlamaz",
      DomainConfig.buildSearchUrl("custom-mirror.org/", "ask laftan anlamaz"),
    )
  }

  @Test
  fun shield_blocksExternalPopupsAndSameTabAdRedirects() {
    val base = "https://dramadizilerim1.com"

    val sameDomainEpisode =
      AdShieldEngine.evaluateNavigation(
        targetUrl = "https://dramadizilerim1.com/dizi/bolum-1",
        activeBaseDomain = base,
        isMainFrame = true,
        shieldEnabled = true,
      )
    assertEquals(GuardDecision.Allow, sameDomainEpisode)

    val intentLaunch =
      AdShieldEngine.evaluateNavigation(
        targetUrl = "intent://promo.app/#Intent;scheme=https;end",
        activeBaseDomain = base,
        isMainFrame = true,
        shieldEnabled = true,
      )
    assertTrue(intentLaunch is GuardDecision.Block)

    val mainFrameAdRedirect =
      AdShieldEngine.evaluateNavigation(
        targetUrl = "https://cdn.popads.net/pop.php?zoneid=123",
        activeBaseDomain = base,
        isMainFrame = true,
        shieldEnabled = true,
      )
    assertTrue(mainFrameAdRedirect is GuardDecision.Block)

    val mainFrameOffDomainFallback =
      AdShieldEngine.evaluateNavigation(
        targetUrl = "https://random-promo-site.xyz/offer",
        activeBaseDomain = base,
        isMainFrame = true,
        shieldEnabled = true,
      )
    assertTrue(mainFrameOffDomainFallback is GuardDecision.Block)
  }

  @Test
  fun shield_preservesLegitimateVideoEmbedsAndMediaStreams() {
    val base = "https://dramadizilerim1.com"

    val iframeEmbed =
      AdShieldEngine.evaluateNavigation(
        targetUrl = "https://ok.ru/videoembed/123456789",
        activeBaseDomain = base,
        isMainFrame = false,
        shieldEnabled = true,
      )
    assertEquals(GuardDecision.Allow, iframeEmbed)

    val hlsPlaylist =
      AdShieldEngine.evaluateSubresource(
        requestUrl = "https://edge-cdn.example.net/stream/master.m3u8?token=abc",
        activeBaseDomain = base,
        shieldEnabled = true,
      )
    assertEquals(GuardDecision.Allow, hlsPlaylist)

    val adScript =
      AdShieldEngine.evaluateSubresource(
        requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
        activeBaseDomain = base,
        shieldEnabled = true,
      )
    assertTrue(adScript is GuardDecision.Block)

    assertFalse(AdShieldEngine.isKnownAdOrTrackerHost("ok.ru"))
    assertTrue(AdShieldEngine.isKnownAdOrTrackerHost("doubleclick.net"))

    assertTrue(AdShieldEngine.isDirectPlayableStreamUrl("https://cdn.example.com/ep1/master.m3u8?t=1"))
    assertTrue(AdShieldEngine.isDirectPlayableStreamUrl("https://cdn.example.com/ep1/video.mp4"))
    assertTrue(AdShieldEngine.isDirectPlayableStreamUrl("https://cdn.example.com/play?id=5&mime=video/mp4"))
    assertFalse(AdShieldEngine.isDirectPlayableStreamUrl("https://cdn.example.com/ep1/seg01.ts"))
    assertFalse(AdShieldEngine.isDirectPlayableStreamUrl("https://doubleclick.net/vast.mp4"))

    assertTrue(
      AdShieldEngine.isVideoRequestHeaders(
        "https://dramadizilerim1.com/api/stream/99881",
        mapOf("Sec-Fetch-Dest" to "video"),
      )
    )
    assertFalse(
      AdShieldEngine.isVideoRequestHeaders(
        "https://cdn.example.com/seg01.ts",
        mapOf("Sec-Fetch-Dest" to "video"),
      )
    )
    assertFalse(
      AdShieldEngine.isVideoRequestHeaders(
        "https://doubleclick.net/pixel",
        mapOf("Sec-Fetch-Dest" to "video"),
      )
    )
  }

  @Test
  fun episodeCandidate_filtersNonEpisodePages() {
    val base = "https://dramadizilerim1.com"

    assertTrue(AdShieldEngine.isCandidateEpisodeUrl("https://dramadizilerim1.com/dizi/ask-1-bolum/", base))
    assertFalse(AdShieldEngine.isCandidateEpisodeUrl("https://dramadizilerim1.com/", base))
    assertFalse(AdShieldEngine.isCandidateEpisodeUrl("https://dramadizilerim1.com/?s=ask", base))
    assertFalse(AdShieldEngine.isCandidateEpisodeUrl("https://dramadizilerim1.com/arama/ask", base))
    assertFalse(AdShieldEngine.isCandidateEpisodeUrl("https://dramadizilerim1.com/kategori/romantik", base))
    assertFalse(AdShieldEngine.isCandidateEpisodeUrl("https://other-site.com/dizi/bolum-1", base))
  }
}
