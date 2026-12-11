/*
 * Copyright (C) 2026 REVEN contributors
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

package com.example.data.remote

import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure Spotify OAuth 2.0 Authorization Code Flow with PKCE (RFC 7636).
 * Uses only a public SPOTIFY_CLIENT_ID and never embeds or transmits a client_secret.
 */
object SpotifyOAuthPkce {
    const val REDIRECT_SCHEME = "reven"
    const val REDIRECT_HOST = "spotify-callback"
    const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"
    const val AUTHORIZE_URL = "https://accounts.spotify.com/authorize"
    const val TOKEN_URL = "https://accounts.spotify.com/api/token"
    const val SCOPES = "user-read-private playlist-read-private playlist-read-collaborative user-library-read"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val secureRandom = SecureRandom()

    fun isClientIdConfigured(clientId: String = BuildConfig.SPOTIFY_CLIENT_ID): Boolean {
        val trimmed = clientId.trim()
        return trimmed.isNotEmpty() && !trimmed.contains("PLACEHOLDER", ignoreCase = true)
    }

    fun hasRequiredPlaylistScopes(grantedScopes: String?): Boolean {
        val raw = grantedScopes?.trim().orEmpty()
        if (raw.isEmpty()) return true
        val scopes = raw.split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()
        return "playlist-read-private" in scopes || "playlist-read-collaborative" in scopes
    }

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            .take(96)
    }

    fun computeCodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun buildAuthorizeUri(
        clientId: String,
        state: String,
        codeChallenge: String,
        redirectUri: String = REDIRECT_URI,
        scopes: String = SCOPES,
    ): Uri = Uri.parse(AUTHORIZE_URL)
        .buildUpon()
        .appendQueryParameter("client_id", clientId.trim())
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("redirect_uri", redirectUri)
        .appendQueryParameter("scope", scopes)
        .appendQueryParameter("state", state)
        .appendQueryParameter("code_challenge_method", "S256")
        .appendQueryParameter("code_challenge", codeChallenge)
        .appendQueryParameter("show_dialog", "true")
        .build()

    sealed interface CallbackResult {
        data class Code(val code: String) : CallbackResult
        data class Cancelled(val reason: String) : CallbackResult
        data class Failed(val message: String) : CallbackResult
    }

    fun isSpotifyCallbackUri(uri: Uri?): Boolean =
        uri != null &&
            uri.scheme.equals(REDIRECT_SCHEME, ignoreCase = true) &&
            uri.host.equals(REDIRECT_HOST, ignoreCase = true)

    fun parseCallbackUri(uri: Uri?, expectedState: String?): CallbackResult {
        if (!isSpotifyCallbackUri(uri)) {
            return CallbackResult.Failed("Authentication failed.")
        }
        val safeUri = uri!!
        val error = safeUri.getQueryParameter("error")?.trim()
        if (!error.isNullOrEmpty()) {
            return if (error.equals("access_denied", ignoreCase = true)) {
                CallbackResult.Cancelled("Spotify authorization was cancelled.")
            } else {
                CallbackResult.Failed("Authentication failed ($error).")
            }
        }

        val returnedState = safeUri.getQueryParameter("state")?.trim()
        if (!expectedState.isNullOrBlank() && returnedState != expectedState) {
            return CallbackResult.Failed("Authentication failed (session mismatch).")
        }

        val code = safeUri.getQueryParameter("code")?.trim()
        if (code.isNullOrEmpty()) {
            return CallbackResult.Failed("Authentication failed (missing authorization code).")
        }
        return CallbackResult.Code(code)
    }

    data class TokenResult(
        val accessToken: String,
        val refreshToken: String?,
        val expiresInSec: Long,
        val scope: String? = null,
    )

    fun exchangeCodeForTokens(
        clientId: String,
        code: String,
        codeVerifier: String,
        httpClient: SpotifyHttpClient,
        redirectUri: String = REDIRECT_URI,
    ): Result<TokenResult> {
        val form = formEncode(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to redirectUri,
            "client_id" to clientId.trim(),
            "code_verifier" to codeVerifier,
        )
        return executeTokenRequest(form, httpClient)
    }

    fun refreshAccessToken(
        clientId: String,
        refreshToken: String,
        httpClient: SpotifyHttpClient,
    ): Result<TokenResult> {
        val form = formEncode(
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
            "client_id" to clientId.trim(),
        )
        return executeTokenRequest(form, httpClient)
    }

    private fun executeTokenRequest(
        formBody: ByteArray,
        httpClient: SpotifyHttpClient,
    ): Result<TokenResult> {
        val resp = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = TOKEN_URL,
                    method = "POST",
                    headers = mapOf("Accept" to "application/json"),
                    body = formBody,
                    contentType = "application/x-www-form-urlencoded",
                ),
            )
        }.getOrElse {
            return Result.failure(IllegalStateException("Internet connection unavailable."))
        }

        if (resp.code == 599) {
            return Result.failure(IllegalStateException("Internet connection unavailable."))
        }

        val obj = runCatching { json.parseToJsonElement(resp.bodyText) as? JsonObject }.getOrNull()
        if (!resp.ok || obj == null) {
            val errDesc = (obj?.get("error_description") as? JsonPrimitive)?.contentOrNull
                ?: (obj?.get("error") as? JsonPrimitive)?.contentOrNull
            val message = if (!errDesc.isNullOrBlank()) {
                "Authentication failed ($errDesc)."
            } else {
                "Authentication failed."
            }
            return Result.failure(IllegalStateException(message))
        }

        val token = (obj["access_token"] as? JsonPrimitive)?.contentOrNull?.trim()
        if (token.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Authentication failed."))
        }
        val refresh = (obj["refresh_token"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val expiresIn = (obj["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600L
        val scope = (obj["scope"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        return Result.success(
            TokenResult(
                accessToken = token,
                refreshToken = refresh,
                expiresInSec = expiresIn,
                scope = scope,
            ),
        )
    }

    private fun formEncode(vararg pairs: Pair<String, String>): ByteArray {
        val body = pairs.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return body.toByteArray(Charsets.UTF_8)
    }
}
