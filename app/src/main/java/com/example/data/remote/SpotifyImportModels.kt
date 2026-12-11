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

import com.example.domain.model.Track

data class SpotifyPlaylistSummary(
    val id: String,
    val name: String,
    val ownerName: String = "",
    val trackCount: Int = 0,
    val artworkUrl: String = "",
    val isLikedCollection: Boolean = false,
    val shareUrl: String = "",
)

data class SpotifyTrackMetadata(
    val spotifyId: String? = null,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val isrc: String? = null,
    val addedAtMs: Long? = null,
)

data class SpotifyUnmatchedTrack(
    val title: String,
    val artist: String,
    val album: String = "",
    val playlistName: String = "",
    val reason: String = "No matching track found",
)

enum class SpotifyLibraryStatus {
    IDLE,
    AUTHENTICATING,
    LOADING_PLAYLISTS,
    LOADED,
    EMPTY,
    AUTH_EXPIRED,
    INSUFFICIENT_PERMISSIONS,
    NETWORK_OR_API_ERROR,
}

data class SpotifyPlaylistPreviewState(
    val playlist: SpotifyPlaylistSummary? = null,
    val isLoading: Boolean = false,
    val tracks: List<SpotifyTrackMetadata> = emptyList(),
    val errorMessage: String? = null,
)

data class SpotifySessionState(
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val isExpired: Boolean = false,
    val libraryStatus: SpotifyLibraryStatus = SpotifyLibraryStatus.IDLE,
    val grantedScopes: String? = null,
    val displayName: String? = null,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val region: String? = null,
    val planLabel: String? = null,
    val accountLabel: String? = null,
    val playlists: List<SpotifyPlaylistSummary> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

data class ResolvedSpotifyLink(
    val kind: String,
    val id: String,
    val name: String,
    val ownerName: String? = null,
    val artworkUrl: String = "",
    val shareUrl: String = "",
    val tracks: List<SpotifyTrackMetadata>,
    val warnings: List<String> = emptyList(),
)

data class ResolvedSpotifyImport(
    val resolvedTracks: List<Track>,
    val unmatchedTracks: List<SpotifyUnmatchedTrack>,
    val skippedDuplicates: Int = 0,
)
