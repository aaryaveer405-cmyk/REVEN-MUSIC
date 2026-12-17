package com.example.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "Single",
    val albumId: String = "",
    val genre: String = "Electronic",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val isDownloadable: Boolean = false,
    val sourceProvider: String = "Audius",
    val localFilePath: String? = null,
    val isLiked: Boolean = false,
    val isVideoAvailable: Boolean = false,
    val videoUrl: String? = null,
    val supportedQualities: List<AudioQuality> = listOf(AudioQuality.STANDARD, AudioQuality.HIGH),
) {
    val effectiveUri: String
        get() = localFilePath?.takeIf { it.isNotBlank() } ?: streamUrl

    val isDownloaded: Boolean
        get() = !localFilePath.isNullOrBlank()

    val displayCodecBadge: String
        get() {
            val u = effectiveUri.lowercase()
            return when {
                u.contains("mime=audio%2fwebm") || u.contains("mime=audio/webm") || u.contains("opus") -> "OPUS"
                u.contains("mime=audio%2fmp4") || u.contains("mime=audio/mp4") || u.contains(".m4a") || u.contains(".aac") -> "M4A"
                u.contains(".flac") -> "FLAC"
                u.contains("piped://") || sourceProvider.contains("YouTube", ignoreCase = true) -> "OPUS"
                else -> "MP3"
            }
        }
}

@Immutable
data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String = "",
    val followersCount: Int = 0,
    val bio: String = "",
    val sourceProvider: String = "Audius",
)

@Immutable
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val artworkUrl: String = "",
    val genre: String = "",
    val year: String = "",
    val trackCount: Int = 0,
    val sourceProvider: String = "Audius",
    val tracks: List<Track> = emptyList(),
)

@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val artworkUrl: String = "",
    val isPinned: Boolean = false,
    val isImported: Boolean = false,
    val importSource: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val tracks: List<Track> = emptyList(),
)

@Immutable
data class LyricLine(
    val timestampMs: Long?,
    val text: String,
)

@Immutable
data class LyricsResult(
    val trackId: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val providerName: String,
    val isUnavailable: Boolean = false,
    val errorMessage: String? = null,
)

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
}

@Immutable
data class DownloadItem(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val status: DownloadStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localPath: String? = null,
    val errorMessage: String? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

enum class AudioQuality(val label: String, val detail: String) {
    DATA_SAVER("Data Saver", "Up to 96 kbps"),
    STANDARD("Standard", "160 kbps MP3"),
    HIGH("High", "320 kbps MP3 / Native Stream"),
}

enum class ThemePreference(val label: String) {
    DARK_OBSIDIAN("Obsidian Dark"),
    DARK_AMOLED("AMOLED Pure Black"),
    LIGHT_MINIMAL("Minimal Light"),
}

enum class FontPreference(val label: String) {
    INTER_EDITORIAL("Inter + Display"),
    INTER_PURE("Inter Clean"),
    COMPACT("Compact"),
    LARGE("Large Accessibility"),
}

enum class RepeatModeState {
    OFF,
    ALL,
    ONE,
}

enum class PlayerStyle(val label: String) {
    MODERN("Modern Ambient"),
    VINYL("Vinyl Disc"),
    BEDSIDE("Bedside Minimal"),
}

enum class PerformanceProfile(val label: String, val detail: String) {
    AUTO("Auto", "Adapt to device hardware & power"),
    LITE("Lite", "Lowest memory & lightest UI"),
    BALANCED("Balanced", "Smooth 60 FPS with light effects"),
    PERFORMANCE("Performance", "Full 60 FPS animations & blur"),
}

@Immutable
data class UserProfile(
    val name: String = "",
    val listenerId: String = "",
    val avatarUri: String? = null,
    val onboardingCompleted: Boolean = false,
    val termsAcceptedVersion: Int = 0,
    val joinedAtMs: Long = 0L,
)

@Immutable
data class PlaybackSettings(
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val crossfadeSeconds: Int = 4,
    val fadeOnPlayPause: Boolean = true,
    val autoplayEnabled: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val reducedMotion: Boolean = false,
    val performanceProfile: PerformanceProfile = PerformanceProfile.AUTO,
    val reduceBlurEffects: Boolean = false,
    val batterySaver: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.DARK_OBSIDIAN,
    val fontPreference: FontPreference = FontPreference.INTER_EDITORIAL,
    val playerStyle: PlayerStyle = PlayerStyle.MODERN,
    val downloadOverWifiOnly: Boolean = false,
    val updateNotificationsEnabled: Boolean = true,
    val equalizerEnabled: Boolean = false,
    val bassBoostStrength: Int = 0, // 0..1000
    val eqPresetIndex: Int = 0,
    val eqBandLevels: List<Int> = emptyList(),
    val lyricsAutoScroll: Boolean = true,
    val lyricsBlurInactive: Boolean = true,
)

@Immutable
data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val recommendedNext: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val volume: Float = 1f,
    val audioSessionId: Int = 0,
    val eqSupported: Boolean = false,
    val eqBandCount: Int = 0,
    val eqBandLabels: List<String> = emptyList(),
    val eqMinLevelMb: Int = -1500,
    val eqMaxLevelMb: Int = 1500,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val keepScreenOn: Boolean = false,
    val errorMessage: String? = null,
)

@Immutable
data class ListeningStats(
    val totalListeningMs: Long = 0L,
    val totalPlays: Int = 0,
    val uniqueSongsCount: Int = 0,
    val topArtists: List<ArtistStat> = emptyList(),
    val topGenres: List<GenreStat> = emptyList(),
    val topSongs: List<TrackStat> = emptyList(),
    val topAlbum: String? = null,
    val personalityTitle: String = "Emerging Listener",
    val personalitySubtitle: String = "Build your sonic signature with every track.",
)

@Immutable
data class ArtistStat(
    val artist: String,
    val playCount: Int,
    val listeningMs: Long,
    val artworkUrl: String = "",
)

@Immutable
data class GenreStat(
    val genre: String,
    val playCount: Int,
    val sharePercent: Int,
)

@Immutable
data class TrackStat(
    val track: Track,
    val playCount: Int,
    val listeningMs: Long,
)

@Immutable
data class WrappedSummary(
    val isMonthly: Boolean,
    val periodLabel: String,
    val uniqueSongsCount: Int,
    val requiredUniqueSongs: Int,
    val isEligible: Boolean,
    val stats: ListeningStats,
    val milestones: List<String>,
)

@Immutable
data class UpdateReleaseInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Int = 0,
    val releaseTitle: String,
    val releaseNotes: String,
    val releaseHtmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long?,
    val publishedAt: String,
    val isMandatory: Boolean = false,
    val isPrerelease: Boolean = false,
    val isNewerThanInstalled: Boolean,
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progress: Float, val bytesDownloaded: Long, val totalBytes: Long) : UpdateDownloadState
    data class ReadyToInstall(
        val filePath: String,
        val contentUriString: String,
        val displayName: String,
        val releaseUrl: String,
        val requiresInstallPermission: Boolean,
    ) : UpdateDownloadState
    data class Failed(
        val message: String,
        val fallbackReleaseUrl: String? = null,
        val isSignatureMismatch: Boolean = false,
    ) : UpdateDownloadState
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val trendingSearches: List<String> = emptyList(),
    val songs: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
)
