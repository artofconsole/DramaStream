package com.example.data

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

sealed interface DomainValidationResult {
  data class Valid(val normalizedUrl: String, val host: String) : DomainValidationResult

  data class Invalid(val reason: DomainErrorReason) : DomainValidationResult
}

enum class DomainErrorReason {
  EMPTY,
  INVALID_FORMAT,
}

object DomainConfig {
  const val DEFAULT_BASE_DOMAIN = "https://dramadizilerim1.com"

  private val HOST_REGEX =
    Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$")

  /**
   * Normalizes user-entered domain input:
   * - Trims whitespace
   * - Prepends https:// when scheme is omitted
   * - Lowercases scheme and host
   * - Trims trailing slashes
   */
  fun normalizeInput(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""

    val withScheme =
      if (
        trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true)
      ) {
        trimmed
      } else if (trimmed.contains("://")) {
        // Preserve unsupported scheme so validation catches it clearly
        trimmed
      } else {
        "https://$trimmed"
      }

    val noTrailingSlashes = withScheme.trimEnd('/')
    return try {
      val uri = URI(noTrailingSlashes)
      val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return noTrailingSlashes
      val host = uri.host?.lowercase(Locale.ROOT) ?: return noTrailingSlashes
      val portPart = if (uri.port != -1) ":${uri.port}" else ""
      val pathPart = uri.rawPath?.trimEnd('/').orEmpty()
      "$scheme://$host$portPart$pathPart"
    } catch (_: Exception) {
      noTrailingSlashes
    }
  }

  fun validate(rawInput: String): DomainValidationResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return DomainValidationResult.Invalid(DomainErrorReason.EMPTY)
    }

    val normalized = normalizeInput(trimmed)
    return try {
      val uri = URI(normalized)
      val scheme = uri.scheme?.lowercase(Locale.ROOT)
      val host = uri.host?.lowercase(Locale.ROOT)
      if (scheme !in setOf("http", "https") || host.isNullOrBlank()) {
        DomainValidationResult.Invalid(DomainErrorReason.INVALID_FORMAT)
      } else if (!HOST_REGEX.matches(host)) {
        DomainValidationResult.Invalid(DomainErrorReason.INVALID_FORMAT)
      } else {
        val tld = host.substringAfterLast('.')
        if (tld.length < 2 || tld.all { it.isDigit() }) {
          DomainValidationResult.Invalid(DomainErrorReason.INVALID_FORMAT)
        } else {
          DomainValidationResult.Valid(normalizedUrl = normalized, host = host)
        }
      }
    } catch (_: Exception) {
      DomainValidationResult.Invalid(DomainErrorReason.INVALID_FORMAT)
    }
  }

  fun extractHost(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return try {
      val normalized =
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
          url
        } else if (url.contains("://")) {
          url
        } else {
          "https://$url"
        }
      URI(normalized).host?.lowercase(Locale.ROOT)?.removePrefix("www.")
    } catch (_: Exception) {
      null
    }
  }

  fun isSameOrSubdomain(candidateHost: String?, baseUrl: String): Boolean {
    val cleanCandidate = candidateHost?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return false
    val cleanBase = extractHost(baseUrl) ?: return false
    return cleanCandidate == cleanBase || cleanCandidate.endsWith(".$cleanBase")
  }

  fun buildHomeUrl(baseDomain: String): String {
    val normalized = normalizeInput(baseDomain).ifBlank { DEFAULT_BASE_DOMAIN }
    return "$normalized/"
  }

  fun buildSearchUrl(baseDomain: String, query: String): String {
    val normalized = normalizeInput(baseDomain).ifBlank { DEFAULT_BASE_DOMAIN }
    val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.toString())
    return "$normalized/?s=$encoded"
  }

  fun buildPathUrl(baseDomain: String, path: String): String {
    val normalized = normalizeInput(baseDomain).ifBlank { DEFAULT_BASE_DOMAIN }
    val cleanPath = path.trimStart('/')
    return if (cleanPath.isEmpty()) "$normalized/" else "$normalized/$cleanPath"
  }
}
