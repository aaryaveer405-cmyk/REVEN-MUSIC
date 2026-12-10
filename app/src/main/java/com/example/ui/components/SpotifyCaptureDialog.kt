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
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.example.data.remote.SpotifyPlaylistManager
import kotlinx.coroutines.delay

fun clearSpotifyWebSession() {
    runCatching {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
    }
    runCatching {
        val storage = WebStorage.getInstance()
        SpotifyPlaylistManager.SPOTIFY_CLEAR_ORIGINS.forEach { origin ->
            storage.deleteOrigin(origin)
        }
    }
}

private fun buildCaptureHookJs(): String {
    val tokHeader = SpotifyPlaylistManager.HEADER_SPOTIFY_TOKEN
    val qryHeader = SpotifyPlaylistManager.HEADER_WEB_PLAYER_QUERY
    return """
        (function() {
          if (window.__revenCaptureInstalled) return;
          window.__revenCaptureInstalled = true;
          var bridge = window.RevenCapture;
          if (!bridge) return;

          var TOK_HDR = '$tokHeader';
          var QRY_HDR = '$qryHeader';
          var ALLOWED_HOSTS = ['spotify.com', 'spotifycdn.com', 'scdn.co'];
          var PLAYER_ORIGIN = 'https://open.spotify.com';

          function sendHeader(name, value, url) {
            try {
              if (name && value && bridge && typeof bridge.onHeader === 'function') {
                bridge.onHeader(String(name), String(value), String(url || location.href));
              }
            } catch (_) {}
          }

          function isPlayerOrigin() {
            try { return location.origin === PLAYER_ORIGIN; } catch (_) { return false; }
          }

          function isAllowedTarget(rawUrl) {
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

          function inspectHeaders(headers, url) {
            if (!isPlayerOrigin() || !isAllowedTarget(url) || !headers) return;
            try {
              if (typeof headers.forEach === 'function') {
                headers.forEach(function(v, k) {
                  var lk = String(k).toLowerCase();
                  if (lk === 'authorization' || lk === 'client-token' || lk === 'app-platform' || lk === 'spotify-app-version') {
                    sendHeader(lk, v, url);
                  }
                });
              } else if (typeof headers === 'object') {
                Object.keys(headers).forEach(function(k) {
                  var lk = String(k).toLowerCase();
                  if (lk === 'authorization' || lk === 'client-token' || lk === 'app-platform' || lk === 'spotify-app-version') {
                    sendHeader(lk, headers[k], url);
                  }
                });
              }
            } catch (_) {}
          }

          function inspectTokenPayload(url, text) {
            if (!isPlayerOrigin() || !text) return;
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
            if (!isPlayerOrigin() || !isAllowedTarget(url)) return;
            if (url.indexOf('pathfinder') === -1) return;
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
            } catch (_) {}
          }

          // Shim EME so WebView does not reject Spotify Web Player startup on devices without Widevine L1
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
              inspectPathfinderRequest(reqUrl, method, bodyText);
              return origFetch.apply(this, arguments).then(function(resp) {
                try {
                  if (resp && resp.clone && (reqUrl.indexOf('/get_access_token') !== -1 || reqUrl.indexOf('/api/token') !== -1)) {
                    resp.clone().text().then(function(t) { inspectTokenPayload(reqUrl, t); }).catch(function() {});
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
            inspectPathfinderRequest(u, xhr.__rvMethod, typeof body === 'string' ? body : null);
            xhr.addEventListener('load', function() {
              try {
                if (typeof xhr.responseText === 'string') {
                  inspectTokenPayload(u, xhr.responseText);
                }
              } catch (_) {}
            });
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()
}

private class RevenSpotifyJsBridge(
    private val onHeaderReceived: (name: String, value: String, url: String) -> Unit,
) {
    @JavascriptInterface
    fun onHeader(name: String, value: String, url: String) {
        onHeaderReceived(name, value, url)
    }
}

@SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
private fun configureCaptureWebView(
    webView: WebView,
    onHeader: (String, String, String) -> Unit,
) {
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
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        useWideViewPort = true
        loadWithOverviewMode = true
        userAgentString = SpotifyPlaylistManager.DESKTOP_USER_AGENT
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, true)
        }
        @Suppress("DEPRECATION")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(
                this,
                SpotifyPlaylistManager.SPOTIFY_PLAYER_ORIGINS,
            )
        }
    }

    webView.addJavascriptInterface(
        RevenSpotifyJsBridge { name, value, url ->
            webView.post { onHeader(name, value, url) }
        },
        "RevenCapture",
    )

    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        runCatching {
            WebViewCompat.addDocumentStartJavaScript(
                webView,
                buildCaptureHookJs(),
                SpotifyPlaylistManager.SPOTIFY_PLAYER_ORIGINS,
            )
        }
    }
}

@Composable
fun SpotifyCaptureDialog(
    onCaptureHeader: (name: String, value: String, url: String) -> Boolean,
    onCookiesUpdated: (String?) -> Boolean,
    onSessionCaptured: () -> Unit,
    onDismiss: () -> Unit,
) {
    val latestOnHeader by rememberUpdatedState(onCaptureHeader)
    val latestOnCookies by rememberUpdatedState(onCookiesUpdated)
    val latestOnCaptured by rememberUpdatedState(onSessionCaptured)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    var mainWebView by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var currentHost by remember { mutableStateOf("accounts.spotify.com") }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var sessionHandled by remember { mutableStateOf(false) }

    fun finishIfReady() {
        if (!sessionHandled) {
            sessionHandled = true
            latestOnCaptured()
        }
    }

    fun pollSpotifyCookies() {
        val cm = CookieManager.getInstance()
        val openCookies = cm.getCookie("https://open.spotify.com/")
        val acctCookies = cm.getCookie("https://accounts.spotify.com/")
        val merged = listOfNotNull(openCookies, acctCookies).joinToString("; ")
        if (merged.isNotBlank() && latestOnCookies(merged)) {
            finishIfReady()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (!sessionHandled) {
                pollSpotifyCookies()
                delay(1500L)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            popupWebView?.destroy()
            popupWebView = null
            mainWebView?.destroy()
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
                    activePopup.destroy()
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
                .testTag("spotify_capture_dialog"),
        ) {
            // Top bar with lock host pill, refresh & close controls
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
                            .background(Color(0xFF1DB954)),
                        contentAlignment = Alignment.Center,
                    ) {
                        SpotifyBrandIcon(modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (popupWebView != null) "Complete sign-in" else "Sign in to Spotify",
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
                                tint = Color(0xFF1DB954),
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
                        onClick = { (popupWebView ?: mainWebView)?.reload() },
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
                                popupWebView?.destroy()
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
                    color = Color(0xFF1DB954),
                    trackColor = Color(0xFF23232A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            } else if (isLoading) {
                LinearProgressIndicator(
                    color = Color(0xFF1DB954),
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
                    text = "Signing in directly with Spotify. Your playlists load automatically once signed in.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFA0A0AA),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF0A0A0E)),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            configureCaptureWebView(this) { name, value, url ->
                                if (latestOnHeader(name, value, url)) {
                                    finishIfReady()
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress
                                    isLoading = newProgress < 100
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?,
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    val child = WebView(context).apply {
                                        configureCaptureWebView(this) { name, value, url ->
                                            if (latestOnHeader(name, value, url)) {
                                                finishIfReady()
                                            }
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                pageProgress = newProgress
                                                isLoading = newProgress < 100
                                            }

                                            override fun onCloseWindow(window: WebView?) {
                                                popupWebView?.destroy()
                                                popupWebView = null
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                isLoading = true
                                                url?.let { currentHost = android.net.Uri.parse(it).host ?: currentHost }
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isLoading = false
                                                view?.evaluateJavascript(buildCaptureHookJs(), null)
                                                pollSpotifyCookies()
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
                                    if (!url.isNullOrBlank()) {
                                        currentHost = android.net.Uri.parse(url).host ?: currentHost
                                    }
                                    view?.evaluateJavascript(buildCaptureHookJs(), null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    if (!url.isNullOrBlank()) {
                                        currentHost = android.net.Uri.parse(url).host ?: currentHost
                                    }
                                    view?.evaluateJavascript(buildCaptureHookJs(), null)
                                    pollSpotifyCookies()
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    return !(url.startsWith("https://") || url.startsWith("http://"))
                                }
                            }
                            mainWebView = this
                            loadUrl(SpotifyPlaylistManager.SPOTIFY_LOGIN_URL)
                        }
                    },
                )

                val childWebView = popupWebView
                if (childWebView != null) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0A0A0E)),
                        factory = { childWebView },
                    )
                }
            }
        }
    }
}
