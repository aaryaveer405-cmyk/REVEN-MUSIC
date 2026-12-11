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

package com.example.data.remote

import androidx.compose.ui.graphics.Color

enum class ImportService(
    val displayName: String,
    val importSourceLabel: String,
    val likedCollectionName: String,
    val supportsDirectTracks: Boolean,
    val accentHex: Long,
    val signInHostLabel: String,
    val heroSubtitle: String,
) {
    SPOTIFY(
        displayName = "Spotify",
        importSourceLabel = "Spotify",
        likedCollectionName = "Liked Songs",
        supportsDirectTracks = false,
        accentHex = 0xFF1DB954L,
        signInHostLabel = "accounts.spotify.com",
        heroSubtitle = "Bring your playlists & Liked Songs",
    ),
    YOUTUBE_MUSIC(
        displayName = "YouTube Music",
        importSourceLabel = "YouTube Music",
        likedCollectionName = "Liked music",
        supportsDirectTracks = true,
        accentHex = 0xFFFF0033L,
        signInHostLabel = "accounts.google.com",
        heroSubtitle = "Sync your library & Liked music directly",
    ),
    APPLE_MUSIC(
        displayName = "Apple Music",
        importSourceLabel = "Apple Music",
        likedCollectionName = "Favourite Songs",
        supportsDirectTracks = false,
        accentHex = 0xFFFA243CL,
        signInHostLabel = "music.apple.com",
        heroSubtitle = "Import your library playlists & songs",
    ),
    TIDAL(
        displayName = "Tidal",
        importSourceLabel = "Tidal",
        likedCollectionName = "My Tracks",
        supportsDirectTracks = false,
        accentHex = 0xFF00D4FFL,
        signInHostLabel = "listen.tidal.com",
        heroSubtitle = "Bring your Tidal playlists & My Tracks",
    );

    val accentColor: Color get() = Color(accentHex)
}

typealias ServiceAccountState = SpotifySessionState
typealias ServiceCollectionSummary = SpotifyPlaylistSummary
