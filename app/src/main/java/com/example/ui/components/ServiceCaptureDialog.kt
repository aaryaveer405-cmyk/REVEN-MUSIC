/*
 * Adapted from Mochy-Music (https://github.com/realidkroo/Mochy-Music)
 * Copyright (C) Mochy-Music contributors
 * Modified and adapted for REVEN (2026-12)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details (root LICENSE file).
 */

package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.data.remote.AppleMusicPlaylistManager
import com.example.data.remote.ImportService
import com.example.data.remote.SpotifyPlaylistManager
import com.example.data.remote.TidalPlaylistManager
import com.example.data.remote.YouTubeMusicAccountManager
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale

internal data class ServiceCaptureConfig(
    val service: ImportService,
    val startUrl: String,
    val startDesktopMode: Boolean,
    val playerOrigins: Set<String>,
    val apiHosts: List<String>,
    val cookieUrls: List<String>,
    val clearOrigins: Collection<String>,
)

internal object ServiceWebViewHelper {
    private const val WEBVIEW_ERR_ABORTED = -3

    val SESSION_HEADERS = setOf(
        "authorization",
        "media-user-token",
        "client-token",
        "app-platform",
        "spotify-app-version",
    )

    private val WV_TOKEN_REGEX = Regex(""";\s*wv\b""", RegexOption.IGNORE_CASE)
    private val VERSION_TOKEN_REGEX = Regex("""\s?Version/\d+(?:\.\d+)*""", RegexOption.IGNORE_CASE)

    fun configFor(service: ImportService): ServiceCaptureConfig = when (service) {
        ImportService.SPOTIFY -> ServiceCaptureConfig(
            service = service,
            startUrl = SpotifyPlaylistManager.SPOTIFY_LOGIN_URL,
            startDesktopMode = false,
            playerOrigins = SpotifyPlaylistManager.SPOTIFY_PLAYER_ORIGINS,
            apiHosts = listOf("spotify.com", "spotifycdn.com", "scdn.co"),
            cookieUrls = listOf("https://open.spotify.com/", "https://accounts.spotify.com/"),
            clearOrigins = SpotifyPlaylistManager.SPOTIFY_CLEAR_ORIGINS,
        )
        ImportService.YOUTUBE_MUSIC -> ServiceCaptureConfig(
            service = service,
            startUrl = YouTubeMusicAccountManager.YOUTUBE_LOGIN_URL,
            startDesktopMode = false,
            playerOrigins = emptySet(),
            apiHosts = listOf("music.youtube.com", "youtube.com", "google.com"),
            cookieUrls = listOf("https://music.youtube.com/", "https://youtube.com/"),
            clearOrigins = YouTubeMusicAccountManager.YOUTUBE_CLEAR_ORIGINS,
        )
        ImportService.APPLE_MUSIC -> ServiceCaptureConfig(
            service = service,
            startUrl = AppleMusicPlaylistManager.APPLE_LOGIN_URL,
            startDesktopMode = false,
            playerOrigins = AppleMusicPlaylistManager.APPLE_PLAYER_ORIGINS,
            apiHosts = listOf("music.apple.com", "amp-api.music.apple.com", "apple.com"),
            cookieUrls = listOf("https://music.apple.com/"),
            clearOrigins = AppleMusicPlaylistManager.APPLE_CLEAR_ORIGINS,
        )
        ImportService.TIDAL -> ServiceCaptureConfig(
            service = service,
            startUrl = TidalPlaylistManager.TIDAL_LOGIN_URL,
            startDesktopMode = true,
            playerOrigins = setOf("https://listen.tidal.com"),
            apiHosts = listOf("tidal.com"),
            cookieUrls = listOf("https://listen.tidal.com/"),
            clearOrigins = TidalPlaylistManager.TIDAL_CLEAR_ORIGINS,
        )
    }

    fun chromeUserAgent(rawUa: String?): String {
        val base = rawUa.orEmpty().trim()
        if (base.isEmpty()) return SpotifyPlaylistManager.DESKTOP_USER_AGENT
        return base
            .replace(WV_TOKEN_REGEX, "")
            .replace(VERSION_TOKEN_REGEX, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    fun isSpotifyPostLoginUrl(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return u.scheme.equals("https", ignoreCase = true) &&
            u.host.equals("open.spotify.com", ignoreCase = true)
    }

    fun isSpotifyAuthUrl(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = u.host?.lowercase(Locale.US).orEmpty()
        val path = u.path?.lowercase(Locale.US).orEmpty()
        return host == "accounts.spotify.com" &&
            (path.startsWith("/login") || path.startsWith("/authorize") || path.contains("/login") || path.contains("/authorize"))
    }

    fun isYouTubeMusicOrigin(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = u.host?.lowercase(Locale.US).orEmpty()
        return u.scheme.equals("https", ignoreCase = true) && host == "music.youtube.com"
    }

    fun isGooglePostLoginHub(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = u.host?.lowercase(Locale.US).orEmpty()
        return u.scheme.equals("https", ignoreCase = true) && host == "myaccount.google.com"
    }

    fun isAllowedRequestUrl(url: String, allowedHosts: List<String>): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (!u.scheme.equals("https", ignoreCase = true)) return false
        val host = u.host?.lowercase(Locale.US) ?: return false
        return allowedHosts.any { suffix -> host == suffix || host.endsWith(".$suffix") }
    }

    fun isPlayerPage(activeUrl: String, playerOrigins: Set<String>): Boolean {
        if (playerOrigins.isEmpty()) return true
        val u = runCatching { Uri.parse(activeUrl) }.getOrNull() ?: return false
        val origin = "${u.scheme?.lowercase(Locale.US)}://${u.host?.lowercase(Locale.US)}"
        return playerOrigins.any { it.equals(origin, ignoreCase = true) }
    }
}

fun clearServiceWebSession(service: ImportService) {
    val cfg = ServiceWebViewHelper.configFor(service)
    runCatching {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
    }
    runCatching {
        val storage = WebStorage.getInstance()
        cfg.clearOrigins.forEach { origin -> storage.deleteOrigin(origin) }
    }
}

fun clearAllImportWebSessions() {
    runCatching {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
    }
    runCatching {
        val storage = WebStorage.getInstance()
        ImportService.entries.flatMap { ServiceWebViewHelper.configFor(it).clearOrigins }.distinct().forEach { origin ->
            storage.deleteOrigin(origin)
        }
    }
}

private const val READ_YTM_CONFIG_JS = """
    (function() {
      try {
        if (window.ytcfg && typeof window.ytcfg.get === 'function') {
          return JSON.stringify({
            visitorData: window.ytcfg.get('VISITOR_DATA') || '',
            dataSyncId: window.ytcfg.get('DATASYNC_ID') || ''
          });
        }
      } catch (_) {}
      return '{}';
    })();
"""

private fun buildServiceCaptureHookJs(config: ServiceCaptureConfig): String {
    val tokHeader = SpotifyPlaylistManager.HEADER_SPOTIFY_TOKEN
    val qryHeader = SpotifyPlaylistManager.HEADER_WEB_PLAYER_QUERY
    val libHeader = SpotifyPlaylistManager.HEADER_WEB_PLAYER_LIBRARY
    val profHeader = SpotifyPlaylistManager.HEADER_WEB_PLAYER_PROFILE
    val appleProbeHeader = AppleMusicPlaylistManager.HEADER_APPLE_PROBE
    val hostsArray = config.apiHosts.joinToString(",") { "'$it'" }
    val originsArray = config.playerOrigins.joinToString(",") { "'$it'" }
    val isSpotify = config.service == ImportService.SPOTIFY
    val isApple = config.service == ImportService.APPLE_MUSIC

    return """
        (function() {
          if (window.__revenCaptureInstalled) return;
          window.__revenCaptureInstalled = true;
          var bridge = window.RevenCapture;
          if (!bridge) return;

          var TOK_HDR = '$tokHeader';
          var QRY_HDR = '$qryHeader';
          var LIB_HDR = '$libHeader';
          var PROF_HDR = '$profHeader';
          var APPLE_HDR = '$appleProbeHeader';
          var ALLOWED_HOSTS = [$hostsArray];
          var PLAYER_ORIGINS = [$originsArray];
          var IS_SPOTIFY = $isSpotify;
          var IS_APPLE = $isApple;

          function sendHeader(name, value, url) {
            try {
              if (name && value && bridge && typeof bridge.onHeader === 'function') {
                bridge.onHeader(String(name), String(value), String(url || location.href));
              }
            } catch (_) {}
          }

          function isPlayerOrigin() {
            if (PLAYER_ORIGINS.length === 0) return true;
            try {
              var cur = location.origin.toLowerCase();
              for (var i = 0; i < PLAYER_ORIGINS.length; i++) {
                if (PLAYER_ORIGINS[i].toLowerCase() === cur) return true;
              }
            } catch (_) {}
            return false;
          }

          function isAllowedTarget(rawUrl) {
            if (ALLOWED_HOSTS.length === 0) return true;
            try {
              var u = new URL(rawUrl, location.href);
              if (u.protocol !== 'https:') return false;
              var host = u.hostname.toLowerCase();
              for (var i = 0; i < ALLOWED_HOSTS.length; i++) {
                var suffix = ALLOWED_HOSTS[i];
                if (host === suffix || host.endsWith('.' + suffix)) return true;
              }
              return false;
            } catch (_) { return false; }
          }

          var SESSION_NAMES = {
            'authorization': true,
            'media-user-token': true,
            'client-token': true,
            'app-platform': true,
            'spotify-app-version': true
          };

          function inspectHeaders(headers, url) {
            if (!isPlayerOrigin() || !isAllowedTarget(url) || !headers) return;
            try {
              if (typeof headers.forEach === 'function') {
                headers.forEach(function(v, k) {
                  var lk = String(k).toLowerCase();
                  if (SESSION_NAMES[lk]) sendHeader(lk, v, url);
                });
              } else if (typeof headers === 'object') {
                Object.keys(headers).forEach(function(k) {
                  var lk = String(k).toLowerCase();
                  if (SESSION_NAMES[lk]) sendHeader(lk, headers[k], url);
                });
              }
            } catch (_) {}
          }

          function inspectTokenPayload(url, text) {
            if (!IS_SPOTIFY || !isPlayerOrigin() || !text) return;
            if (url.indexOf('/get_access_token') === -1 && url.indexOf('/api/token') === -1) return;
            try {
              var data = JSON.parse(text);
              if (data && data.accessToken) {
                sendHeader(TOK_HDR, JSON.stringify({
                  token: data.accessToken,
                  clientId: data.clientId || '',
                  clientVersion: data.clientVersion || '',
                  anonymous: !!data.isAnonymous
                }), url);
              }
            } catch (_) {}
          }

          function inspectPathfinderRequest(url, method, bodyText) {
            if (!IS_SPOTIFY || !isPlayerOrigin() || !isAllowedTarget(url)) return null;
            if (url.indexOf('pathfinder') === -1) return null;
            try {
              var u = new URL(url, location.href);
              var opName = u.searchParams.get('operationName');
              var extRaw = u.searchParams.get('extensions');
              var hash = null;
              if (extRaw) {
                var ext = JSON.parse(extRaw);
                hash = ext && ext.persistedQuery && ext.persistedQuery.sha256Hash;
              }
              if ((!opName || !hash) && bodyText) {
                var parsed = JSON.parse(bodyText);
                opName = opName || parsed.operationName;
                hash = hash || (parsed.extensions && parsed.extensions.persistedQuery && parsed.extensions.persistedQuery.sha256Hash);
              }
              if (opName && hash) {
                sendHeader(QRY_HDR, JSON.stringify({
                  name: opName,
                  hash: hash,
                  url: u.origin + u.pathname,
                  post: String(method || 'POST').toUpperCase() === 'POST',
                  guessed: false
                }), url);
              }
              return opName;
            } catch (_) { return null; }
          }

          function inspectPathfinderResponse(opName, url, text) {
            if (!IS_SPOTIFY || !isPlayerOrigin() || !text) return;
            if (url.indexOf('pathfinder') === -1) return;
            try {
              var lowerOp = String(opName || '').toLowerCase();
              if (lowerOp.indexOf('library') !== -1 || text.indexOf('"libraryV') !== -1) {
                sendHeader(LIB_HDR, text, url);
              }
              if (lowerOp.indexOf('profile') !== -1 || text.indexOf('"profile":{"') !== -1) {
                sendHeader(PROF_HDR, text, url);
              }
            } catch (_) {}
          }

          function extractSessionScript() {
            if (!IS_SPOTIFY || !isPlayerOrigin()) return;
            try {
              var el = document.getElementById('session');
              if (el && el.textContent) {
                var data = JSON.parse(el.textContent);
                if (data && data.accessToken) {
                  sendHeader(TOK_HDR, JSON.stringify({
                    token: data.accessToken,
                    clientId: data.clientId || '',
                    clientVersion: data.clientVersion || '',
                    anonymous: !!data.isAnonymous
                  }), location.href);
                }
              }
            } catch (_) {}
          }

          if (IS_SPOTIFY) {
            extractSessionScript();
            document.addEventListener('DOMContentLoaded', extractSessionScript);
            setTimeout(extractSessionScript, 400);
          }

          // Spotify persisted query hash scanner (Mochy SpotifyFindQueriesJs pattern + single/object variants)
          if (IS_SPOTIFY) {
            var scanQueries = function() {
              try {
                if (!isPlayerOrigin()) return;
                extractSessionScript();
                var scripts = document.querySelectorAll('script[src]');
                for (var i = 0; i < scripts.length; i++) {
                  var src = scripts[i].src || '';
                  if (src.indexOf('web-player') !== -1 || src.indexOf('spotifycdn.com') !== -1) {
                    fetch(src).then(function(r) { return r.text(); }).then(function(txt) {
                      var re = /['"]([A-Za-z0-9_]+)['"]\s*,\s*['"]query['"]\s*,\s*['"]([0-9a-f]{64})['"]/g;
                      var m;
                      while ((m = re.exec(txt)) !== null) {
                        sendHeader(QRY_HDR, JSON.stringify({
                          name: m[1],
                          hash: m[2],
                          url: 'https://api-partner.spotify.com/pathfinder/v2/query',
                          post: true,
                          guessed: true
                        }), location.href);
                      }
                    }).catch(function() {});
                  }
                }
              } catch (_) {}
            };
            setTimeout(scanQueries, 750);
          }

          // Apple Music MusicKit JS instance probe (Mochy ApplePageProbeJs pattern)
          if (IS_APPLE) {
            var appleProbeCount = 0;
            var appleTimer = setInterval(function() {
              appleProbeCount++;
              if (appleProbeCount > 30) { clearInterval(appleTimer); return; }
              try {
                if (window.MusicKit && typeof window.MusicKit.getInstance === 'function') {
                  var mk = window.MusicKit.getInstance();
                  if (mk && mk.musicUserToken) {
                    sendHeader(APPLE_HDR, JSON.stringify({
                      devToken: mk.developerToken || '',
                      userToken: mk.musicUserToken || ''
                    }), location.href);
                    clearInterval(appleTimer);
                  }
                }
              } catch (_) {}
            }, 800);
          }

          // EME shim so WebView does not reject web players lacking Widevine L1
          try {
            if (navigator && typeof navigator.requestMediaKeySystemAccess === 'function') {
              var origEme = navigator.requestMediaKeySystemAccess.bind(navigator);
              navigator.requestMediaKeySystemAccess = function(ks, cfgs) {
                return origEme(ks, cfgs).catch(function() {
                  return {
                    keySystem: ks,
                    getConfiguration: function() { return (cfgs && cfgs[0]) || {}; },
                    createMediaKeys: function() {
                      return Promise.resolve({
                        setServerCertificate: function() { return Promise.resolve(true); },
                        createSession: function() {
                          return {
                            closed: Promise.resolve(),
                            keyStatuses: new Map(),
                            expiration: NaN,
                            sessionId: 'reven-shim',
                            addEventListener: function() {},
                            removeEventListener: function() {},
                            generateRequest: function() { return Promise.resolve(); },
                            update: function() { return Promise.resolve(); },
                            close: function() { return Promise.resolve(); },
                            load: function() { return Promise.resolve(false); },
                            remove: function() { return Promise.resolve(); }
                          };
                        }
                      });
                    }
                  };
                });
              };
            }
          } catch (_) {}

          var origFetch = window.fetch;
          if (typeof origFetch === 'function') {
            window.fetch = function(input, init) {
              var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
              var method = (init && init.method) || (input && input.method) || 'GET';
              var bodyText = (init && typeof init.body === 'string') ? init.body : null;
              if (input && input.headers) inspectHeaders(input.headers, reqUrl);
              if (init && init.headers) inspectHeaders(init.headers, reqUrl);
              var pfOp = inspectPathfinderRequest(reqUrl, method, bodyText);
              return origFetch.apply(this, arguments).then(function(resp) {
                try {
                  if (IS_SPOTIFY && resp && resp.clone) {
                    if (reqUrl.indexOf('/get_access_token') !== -1 || reqUrl.indexOf('/api/token') !== -1) {
                      resp.clone().text().then(function(t) { inspectTokenPayload(reqUrl, t); }).catch(function() {});
                    } else if (reqUrl.indexOf('pathfinder') !== -1) {
                      resp.clone().text().then(function(t) { inspectPathfinderResponse(pfOp, reqUrl, t); }).catch(function() {});
                    }
                  }
                } catch (_) {}
                return resp;
              });
            };
          }

          var origOpen = XMLHttpRequest.prototype.open;
          var origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
          var origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.open = function(method, url) {
            this.__rvMethod = method;
            this.__rvUrl = url;
            this.__rvHeaders = {};
            return origOpen.apply(this, arguments);
          };
          XMLHttpRequest.prototype.setRequestHeader = function(k, v) {
            if (!this.__rvHeaders) this.__rvHeaders = {};
            this.__rvHeaders[k] = v;
            return origSetHeader.apply(this, arguments);
          };
          XMLHttpRequest.prototype.send = function(body) {
            var xhr = this;
            var u = xhr.__rvUrl || '';
            inspectHeaders(xhr.__rvHeaders, u);
            var pfOp = inspectPathfinderRequest(u, xhr.__rvMethod, typeof body === 'string' ? body : null);
            xhr.addEventListener('load', function() {
              try {
                if (IS_SPOTIFY && typeof xhr.responseText === 'string') {
                  inspectTokenPayload(u, xhr.responseText);
                  if (u.indexOf('pathfinder') !== -1) {
                    inspectPathfinderResponse(pfOp, u, xhr.responseText);
                  }
                }
              } catch (_) {}
            });
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()
}

private class RevenServiceJsBridge(
    private val onHeaderReceived: (name: String, value: String, url: String) -> Unit,
) {
    @JavascriptInterface
    fun onHeader(name: String, value: String, url: String) {
        onHeaderReceived(name, value, url)
    }
}

private fun disableForcedDarkening(webView: WebView) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { webView.isForceDarkAllowed = false }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, false) }
    }
    @Suppress("DEPRECATION")
    if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
        runCatching { WebSettingsCompat.setForceDark(webView.settings, WebSettingsCompat.FORCE_DARK_OFF) }
    }
}

private fun applyWebViewSiteMode(webView: WebView, desktopSite: Boolean, defaultMobileUa: String) {
    webView.settings.apply {
        userAgentString = if (desktopSite) {
            SpotifyPlaylistManager.DESKTOP_USER_AGENT
        } else {
            ServiceWebViewHelper.chromeUserAgent(defaultMobileUa)
        }
        loadWithOverviewMode = desktopSite
        useWideViewPort = true
    }
}

private fun destroyWebViewLater(webView: WebView?) {
    val target = webView ?: return
    Handler(Looper.getMainLooper()).post {
        runCatching {
            target.stopLoading()
            (target.parent as? ViewGroup)?.removeView(target)
        }
    }
    Handler(Looper.getMainLooper()).postDelayed(
        { runCatching { target.destroy() } },
        500L,
    )
}

private fun createLightWebContext(context: Context): Context =
    ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Light_NoActionBar)

@SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
private fun configureServiceWebView(
    webView: WebView,
    config: ServiceCaptureConfig,
    desktopSite: Boolean,
    defaultMobileUa: String,
    onHeader: (String, String, String) -> Unit,
) {
    webView.layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    // Solid white canvas prevents blank/black rendering during CSS boot on auth pages
    webView.setBackgroundColor(android.graphics.Color.WHITE)

    CookieManager.getInstance().apply {
        setAcceptCookie(true)
        setAcceptThirdPartyCookies(webView, true)
    }

    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        javaScriptCanOpenWindowsAutomatically = true
        setSupportMultipleWindows(true)
        allowFileAccess = false
        allowContentAccess = false
        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        applyWebViewSiteMode(webView, desktopSite, defaultMobileUa)
        @Suppress("DEPRECATION")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
        }
    }
    disableForcedDarkening(webView)

    webView.addJavascriptInterface(
        RevenServiceJsBridge { name, value, url ->
            webView.post { onHeader(name, value, url) }
        },
        "RevenCapture",
    )

    if (config.playerOrigins.isNotEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        runCatching {
            WebViewCompat.addDocumentStartJavaScript(
                webView,
                buildServiceCaptureHookJs(config),
                config.playerOrigins,
            )
        }
    }
}

@Composable
fun ServiceCaptureDialog(
    service: ImportService,
    onCaptureHeader: (service: ImportService, name: String, value: String, url: String) -> Boolean,
    onCookiesUpdated: (service: ImportService, cookieString: String?) -> Boolean,
    onYouTubeSessionCaptured: (cookie: String, visitorData: String?, dataSyncId: String?) -> Boolean = { _, _, _ -> false },
    isCaptureReady: (ImportService) -> Boolean = { true },
    onSessionCaptured: (ImportService) -> Unit,
    onDismiss: () -> Unit,
) {
    val config = remember(service) { ServiceWebViewHelper.configFor(service) }
    val latestOnHeader by rememberUpdatedState(onCaptureHeader)
    val latestOnCookies by rememberUpdatedState(onCookiesUpdated)
    val latestOnYouTubeSession by rememberUpdatedState(onYouTubeSessionCaptured)
    val latestIsCaptureReady by rememberUpdatedState(isCaptureReady)
    val latestOnCaptured by rememberUpdatedState(onSessionCaptured)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    var mainWebView by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var currentHost by remember(service) { mutableStateOf(service.signInHostLabel) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var hasRenderedFirstPage by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var desktopMode by remember(service) { mutableStateOf(config.startDesktopMode) }
    var defaultMobileUa by remember { mutableStateOf("") }
    var activeUrl by remember(service) { mutableStateOf(config.startUrl) }
    var sessionHandled by remember(service) { mutableStateOf(false) }
    var hasBasicSpotifySession by remember(service) { mutableStateOf(false) }

    fun finishIfReady() {
        if (!sessionHandled) {
            sessionHandled = true
            latestOnCaptured(service)
        }
    }

    fun checkYouTubeSession(view: WebView?, url: String) {
        if (service != ImportService.YOUTUBE_MUSIC || sessionHandled) return
        if (!ServiceWebViewHelper.isYouTubeMusicOrigin(url)) return
        val cm = CookieManager.getInstance()
        val cookie = listOfNotNull(
            cm.getCookie("https://music.youtube.com/"),
            cm.getCookie("https://youtube.com/"),
        ).joinToString("; ")
        if (!YouTubeMusicAccountManager.hasSapisid(cookie)) return
        val targetView = view ?: mainWebView ?: return
        targetView.evaluateJavascript(READ_YTM_CONFIG_JS) { raw ->
            val cleanedJson = raw?.removeSurrounding("\"")
                ?.replace("\\\"", "\"")
                ?.replace("\\\\", "\\")
                .orEmpty()
            val obj = runCatching { JSONObject(cleanedJson) }.getOrNull()
            val vData = obj?.optString("visitorData")?.takeIf { it.isNotBlank() }
            val dSync = obj?.optString("dataSyncId")?.takeIf { it.isNotBlank() }
            if (latestOnYouTubeSession(cookie, vData, dSync)) {
                finishIfReady()
            }
        }
    }

    fun pollServiceCookies() {
        if (sessionHandled) return
        val cm = CookieManager.getInstance()
        val merged = config.cookieUrls.mapNotNull { cm.getCookie(it) }.joinToString("; ")
        if (service == ImportService.YOUTUBE_MUSIC) {
            if (ServiceWebViewHelper.isYouTubeMusicOrigin(activeUrl) &&
                YouTubeMusicAccountManager.hasSapisid(merged)
            ) {
                checkYouTubeSession(mainWebView, activeUrl)
            }
            return
        }
        if (merged.isNotBlank() && latestOnCookies(service, merged)) {
            if (service == ImportService.SPOTIFY) {
                hasBasicSpotifySession = true
                if (ServiceWebViewHelper.isSpotifyPostLoginUrl(activeUrl) && latestIsCaptureReady(service)) {
                    finishIfReady()
                }
            } else {
                finishIfReady()
            }
        }
    }

    fun handleHeaderCapture(name: String, value: String, url: String) {
        if (sessionHandled) return
        if (latestOnHeader(service, name, value, url)) {
            if (service == ImportService.SPOTIFY) {
                hasBasicSpotifySession = true
                if (ServiceWebViewHelper.isSpotifyPostLoginUrl(activeUrl) && latestIsCaptureReady(service)) {
                    finishIfReady()
                }
            } else {
                finishIfReady()
            }
        }
    }

    fun maybeToggleSpotifyDesktop(view: WebView?, url: String) {
        if (service != ImportService.SPOTIFY || view == null) return
        val cm = CookieManager.getInstance()
        val spCookies = listOfNotNull(
            cm.getCookie("https://open.spotify.com/"),
            cm.getCookie("https://accounts.spotify.com/"),
        ).joinToString("; ")
        val hasSpDc = spCookies.contains("sp_dc=", ignoreCase = true)

        if (ServiceWebViewHelper.isSpotifyPostLoginUrl(url) && !desktopMode && hasSpDc) {
            desktopMode = true
            applyWebViewSiteMode(view, desktopSite = true, defaultMobileUa = defaultMobileUa)
            view.loadUrl("https://open.spotify.com/collection/tracks")
        } else if (ServiceWebViewHelper.isSpotifyAuthUrl(url) && desktopMode) {
            desktopMode = false
            applyWebViewSiteMode(view, desktopSite = false, defaultMobileUa = defaultMobileUa)
            view.reload()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, service) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (!sessionHandled) {
                pollServiceCookies()
                delay(1200L)
            }
        }
    }

    LaunchedEffect(hasBasicSpotifySession, activeUrl, service) {
        if (service == ImportService.SPOTIFY &&
            hasBasicSpotifySession &&
            ServiceWebViewHelper.isSpotifyPostLoginUrl(activeUrl) &&
            !sessionHandled
        ) {
            // Wait up to 4.5s for open.spotify.com to capture libraryV3 / client-token / profileAttributes
            repeat(9) {
                if (latestIsCaptureReady(ImportService.SPOTIFY)) {
                    finishIfReady()
                    return@LaunchedEffect
                }
                delay(500L)
            }
            finishIfReady()
        }
    }

    LaunchedEffect(isLoading, hasRenderedFirstPage, loadError, service) {
        if (isLoading && !hasRenderedFirstPage && loadError == null) {
            delay(20_000L)
            if (isLoading && !hasRenderedFirstPage && loadError == null) {
                loadError = "Unable to reach ${service.displayName} sign-in. Check your internet connection or tap Retry."
                isLoading = false
            }
        }
    }

    DisposableEffect(service) {
        onDispose {
            destroyWebViewLater(popupWebView)
            popupWebView = null
            destroyWebViewLater(mainWebView)
            mainWebView = null
        }
    }

    Dialog(
        onDismissRequest = { latestOnDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler {
            val activePopup = popupWebView
            val activeMain = mainWebView
            when {
                activePopup != null && activePopup.canGoBack() -> activePopup.goBack()
                activePopup != null -> {
                    destroyWebViewLater(activePopup)
                    popupWebView = null
                }
                activeMain != null && activeMain.canGoBack() -> activeMain.goBack()
                else -> latestOnDismiss()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0E))
                .safeDrawingPadding()
                .testTag(if (service == ImportService.SPOTIFY) "spotify_capture_dialog" else "service_capture_dialog"),
        ) {
            // Top bar with brand emblem, host lock pill, reload, and close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141418))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(service.accentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (service == ImportService.SPOTIFY) {
                            SpotifyBrandIcon(modifier = Modifier.size(18.dp))
                        } else {
                            Text(
                                text = service.displayName.take(1),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (popupWebView != null) "Complete sign-in" else "Sign in to ${service.displayName}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = service.accentColor,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = currentHost,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9E9EA8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            loadError = null
                            isLoading = true
                            val target = popupWebView ?: mainWebView
                            target?.reload()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spotify_webview_refresh"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload sign-in page",
                            tint = Color.White,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (popupWebView != null) {
                                destroyWebViewLater(popupWebView)
                                popupWebView = null
                            } else {
                                latestOnDismiss()
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spotify_webview_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close sign-in",
                            tint = Color.White,
                        )
                    }
                }
            }

            if (isLoading && pageProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { pageProgress / 100f },
                    color = service.accentColor,
                    trackColor = Color(0xFF23232A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            } else if (isLoading) {
                LinearProgressIndicator(
                    color = service.accentColor,
                    trackColor = Color(0xFF23232A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }

            // Reassurance banner
            Surface(
                color = Color(0xFF16161C),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, Color.White.copy(alpha = 0.06f)),
            ) {
                Text(
                    text = if (service == ImportService.SPOTIFY && hasBasicSpotifySession) {
                        "Signed in — syncing your Spotify profile & playlists..."
                    } else {
                        "Signing in directly with ${service.displayName}. Your library loads automatically once connected."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (service == ImportService.SPOTIFY && hasBasicSpotifySession) service.accentColor else Color(0xFFA0A0AA),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            // Light container guarantees real external login pages never show invisible text or a pitch-black WebView frame
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.White),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { rawContext ->
                        val lightCtx = createLightWebContext(rawContext)
                        WebView(lightCtx).apply {
                            defaultMobileUa = settings.userAgentString
                            configureServiceWebView(
                                webView = this,
                                config = config,
                                desktopSite = desktopMode,
                                defaultMobileUa = defaultMobileUa,
                                onHeader = { name, value, url -> handleHeaderCapture(name, value, url) },
                            )
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress
                                    isLoading = newProgress < 100
                                    if (newProgress >= 35) hasRenderedFirstPage = true
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    val req = request ?: return
                                    val originUrl = req.origin?.toString().orEmpty()
                                    val allowed = ServiceWebViewHelper.isAllowedRequestUrl(originUrl, config.apiHosts)
                                    val wantsMediaId = req.resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)
                                    if (allowed && wantsMediaId) {
                                        req.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                                    } else {
                                        req.deny()
                                    }
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?,
                                ): Boolean {
                                    if (!isUserGesture) return false
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    val child = WebView(lightCtx).apply {
                                        configureServiceWebView(
                                            webView = this,
                                            config = config,
                                            desktopSite = false,
                                            defaultMobileUa = defaultMobileUa,
                                            onHeader = { name, value, url -> handleHeaderCapture(name, value, url) },
                                        )
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                pageProgress = newProgress
                                                isLoading = newProgress < 100
                                            }

                                            override fun onPermissionRequest(request: PermissionRequest?) {
                                                val req = request ?: return
                                                val originUrl = req.origin?.toString().orEmpty()
                                                if (ServiceWebViewHelper.isAllowedRequestUrl(originUrl, config.apiHosts) &&
                                                    req.resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)
                                                ) {
                                                    req.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                                                } else {
                                                    req.deny()
                                                }
                                            }

                                            override fun onCloseWindow(window: WebView?) {
                                                destroyWebViewLater(popupWebView)
                                                popupWebView = null
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                isLoading = true
                                                loadError = null
                                                if (!url.isNullOrBlank()) {
                                                    activeUrl = url
                                                    currentHost = Uri.parse(url).host ?: currentHost
                                                }
                                                view?.evaluateJavascript(buildServiceCaptureHookJs(config), null)
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isLoading = false
                                                hasRenderedFirstPage = true
                                                view?.evaluateJavascript(buildServiceCaptureHookJs(config), null)
                                                if (!url.isNullOrBlank()) {
                                                    activeUrl = url
                                                    maybeToggleSpotifyDesktop(view, url)
                                                    checkYouTubeSession(view, url)
                                                }
                                                pollServiceCookies()
                                            }

                                            override fun shouldInterceptRequest(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): WebResourceResponse? {
                                                inspectInterceptedRequest(view, request, config, activeUrl, ::handleHeaderCapture)
                                                return null
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?,
                                            ) {
                                                if (request?.isForMainFrame == true && error?.errorCode != -3) {
                                                    loadError = "Unable to load ${service.displayName} sign-in (${error?.description ?: "network error"})."
                                                    isLoading = false
                                                }
                                            }
                                        }
                                    }
                                    popupWebView = child
                                    transport.webView = child
                                    resultMsg.sendToTarget()
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    loadError = null
                                    if (!url.isNullOrBlank() && url != "about:blank") {
                                        activeUrl = url
                                        currentHost = Uri.parse(url).host ?: currentHost
                                    }
                                    view?.evaluateJavascript(buildServiceCaptureHookJs(config), null)
                                }

                                override fun onPageCommitVisible(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank() && url != "about:blank" && loadError == null) {
                                        hasRenderedFirstPage = true
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    if (!url.isNullOrBlank() && url != "about:blank") {
                                        hasRenderedFirstPage = true
                                        activeUrl = url
                                        currentHost = Uri.parse(url).host ?: currentHost
                                        maybeToggleSpotifyDesktop(view, url)
                                        if (service == ImportService.YOUTUBE_MUSIC && ServiceWebViewHelper.isGooglePostLoginHub(url)) {
                                            view?.loadUrl(YouTubeMusicAccountManager.YOUTUBE_MUSIC_ORIGIN)
                                        } else {
                                            checkYouTubeSession(view, url)
                                        }
                                    }
                                    view?.evaluateJavascript(buildServiceCaptureHookJs(config), null)
                                    pollServiceCookies()
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    inspectInterceptedRequest(view, request, config, activeUrl, ::handleHeaderCapture)
                                    return null
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    return !(url.startsWith("https://") || url.startsWith("http://"))
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true && error?.errorCode != -3) {
                                        loadError = "Unable to load ${service.displayName} sign-in (${error?.description ?: "connection error"})."
                                        isLoading = false
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?,
                                ) {
                                    val code = errorResponse?.statusCode ?: 0
                                    if (request?.isForMainFrame == true && (code >= 500 || code == 404)) {
                                        loadError = "${service.displayName} returned HTTP $code. Tap Retry to reload."
                                        isLoading = false
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    loadError = "The sign-in page closed unexpectedly. Tap Retry to continue."
                                    isLoading = false
                                    return true
                                }
                            }
                            mainWebView = this
                            loadUrl(config.startUrl)
                        }
                    },
                )

                val childWebView = popupWebView
                if (childWebView != null) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White),
                        factory = { childWebView },
                    )
                }

                // Initial handshake loader so user never sees a blank canvas on slow connections
                if (isLoading && !hasRenderedFirstPage && loadError == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF101014)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(
                                color = service.accentColor,
                                strokeWidth = 3.dp,
                            )
                            Text(
                                text = "Connecting to ${service.displayName}...",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                            Text(
                                text = config.startUrl.removePrefix("https://").substringBefore("/"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9898A6),
                            )
                        }
                    }
                }

                // Explicit error state (never leaves user staring at a broken or black screen)
                val err = loadError
                if (err != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0E0E13))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF1A1A22))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF5252).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFFF7B7B),
                                )
                            }
                            Text(
                                text = "${service.displayName} sign-in unavailable",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB4B4C2),
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = { latestOnDismiss() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize(),
                                ) {
                                    Text("Close", color = Color.White)
                                }
                                Button(
                                    onClick = {
                                        loadError = null
                                        isLoading = true
                                        hasRenderedFirstPage = false
                                        val target = popupWebView ?: mainWebView
                                        if (target != null) {
                                            target.loadUrl(config.startUrl)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = service.accentColor,
                                        contentColor = Color(0xFF0A0A0E),
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("service_webview_retry"),
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun inspectInterceptedRequest(
    view: WebView?,
    request: WebResourceRequest?,
    config: ServiceCaptureConfig,
    activeUrl: String,
    onHeader: (String, String, String) -> Unit,
) {
    val req = request ?: return
    val url = req.url?.toString().orEmpty()
    if (url.isBlank()) return
    if (!ServiceWebViewHelper.isPlayerPage(activeUrl, config.playerOrigins)) return
    if (!ServiceWebViewHelper.isAllowedRequestUrl(url, config.apiHosts)) return
    val hdrs = req.requestHeaders ?: return
    for ((k, v) in hdrs) {
        val lk = k.lowercase(Locale.US)
        if (lk in ServiceWebViewHelper.SESSION_HEADERS && v.isNotBlank()) {
            view?.post { onHeader(lk, v, url) }
        }
    }
}
