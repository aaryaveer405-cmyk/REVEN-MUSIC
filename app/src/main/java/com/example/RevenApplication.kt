package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.annotation.ExperimentalCoilApi
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import com.example.data.local.RevenDatabase
import com.example.data.local.SecureTokenStorage
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AudiusProvider
import com.example.data.remote.CatalogEngine
import com.example.data.remote.CatalogTrackSearchBackend
import com.example.data.remote.DeezerProvider
import com.example.data.remote.GitHubUpdateService
import com.example.data.remote.InternetArchiveProvider
import com.example.data.remote.ItunesMetadataProvider
import com.example.data.remote.LocalAudioImporter
import com.example.data.remote.LrclibLyricsProvider
import com.example.data.remote.LyricsEngine
import com.example.data.remote.LyricsOvhProvider
import com.example.data.remote.PipedYouTubeProvider
import com.example.data.remote.PlaylistImporter
import com.example.data.remote.SpotifyPlaylistManager
import com.example.data.remote.TrackMatcher
import com.example.data.repository.RevenRepository
import com.example.domain.model.PlaybackSettings
import com.example.player.RevenDownloadManager
import com.example.player.RevenPlayerController
import com.example.ui.components.clearArtworkAccentCache
import com.example.ui.performance.DeviceCapabilities
import com.example.ui.performance.DevicePerformanceMonitor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(private val application: Application) {
    val deviceCapabilities: DeviceCapabilities by lazy {
        DevicePerformanceMonitor.inspectCapabilities(application)
    }
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val database: RevenDatabase by lazy { RevenDatabase.getInstance(application) }

    val preferences: UserPreferencesRepository by lazy { UserPreferencesRepository(application) }

    val repository: RevenRepository by lazy {
        RevenRepository(
            trackDao = database.trackDao(),
            playlistDao = database.playlistDao(),
            historyDao = database.listeningHistoryDao(),
            searchHistoryDao = database.searchHistoryDao(),
        )
    }

    val jioSaavnProvider: com.example.data.remote.JioSaavnProvider by lazy { com.example.data.remote.JioSaavnProvider(okHttpClient) }
    val audiusProvider: AudiusProvider by lazy { AudiusProvider(okHttpClient) }
    val deezerProvider: DeezerProvider by lazy { DeezerProvider(okHttpClient) }
    val pipedYouTubeProvider: PipedYouTubeProvider by lazy { PipedYouTubeProvider(okHttpClient) }
    val archiveProvider: InternetArchiveProvider by lazy { InternetArchiveProvider(okHttpClient) }
    val itunesProvider: ItunesMetadataProvider by lazy { ItunesMetadataProvider(okHttpClient) }
    val localAudioImporter: LocalAudioImporter by lazy { LocalAudioImporter(application) }

    val catalogEngine: CatalogEngine by lazy {
        CatalogEngine(
            jioSaavnProvider = jioSaavnProvider,
            audiusProvider = audiusProvider,
            deezerProvider = deezerProvider,
            pipedYouTubeProvider = pipedYouTubeProvider,
            archiveProvider = archiveProvider,
            itunesProvider = itunesProvider,
            trackDao = database.trackDao(),
        )
    }

    val lyricsEngine: LyricsEngine by lazy {
        LyricsEngine(
            providers = listOf(
                LrclibLyricsProvider(okHttpClient),
                LyricsOvhProvider(okHttpClient),
            ),
            lyricsCacheDao = database.lyricsCacheDao(),
        )
    }

    val secureTokenStorage: SecureTokenStorage by lazy { SecureTokenStorage(application) }

    val trackMatcher: TrackMatcher by lazy {
        TrackMatcher(
            CatalogTrackSearchBackend(
                jioSaavnProvider = jioSaavnProvider,
                pipedYouTubeProvider = pipedYouTubeProvider,
                audiusProvider = audiusProvider,
                archiveProvider = archiveProvider,
            ),
        )
    }

    val spotifyPlaylistManager: SpotifyPlaylistManager by lazy {
        SpotifyPlaylistManager(
            storage = secureTokenStorage,
            okHttpClient = okHttpClient,
        )
    }

    val playlistImporter: PlaylistImporter by lazy {
        PlaylistImporter(
            context = application,
            okHttpClient = okHttpClient,
            spotifyPlaylistManager = spotifyPlaylistManager,
            trackMatcher = trackMatcher,
            deezerProvider = deezerProvider,
            pipedYouTubeProvider = pipedYouTubeProvider,
        )
    }

    val downloadManager: RevenDownloadManager by lazy {
        RevenDownloadManager(
            context = application,
            okHttpClient = okHttpClient,
            downloadDao = database.downloadDao(),
            trackDao = database.trackDao(),
            catalogEngine = catalogEngine,
        )
    }

    val playerController: RevenPlayerController by lazy {
        RevenPlayerController(
            context = application,
            repository = repository,
            preferences = preferences,
            catalogEngine = catalogEngine,
        )
    }

    val updateService: GitHubUpdateService by lazy {
        GitHubUpdateService(
            context = application,
            okHttpClient = okHttpClient,
            preferences = preferences,
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearImageCache(): Long {
        val loader = application.imageLoader
        runCatching { loader.memoryCache?.clear() }
        clearArtworkAccentCache()
        val artCacheDir = File(application.cacheDir, "reven_artwork_cache")
        val bytesBefore = dirSizeBytes(artCacheDir)
        runCatching { loader.diskCache?.clear() }
        runCatching { artCacheDir.deleteRecursively() }
        return bytesBefore
    }

    fun clearTemporaryCache(): Long {
        var clearedBytes = 0L
        val artCacheDir = File(application.cacheDir, "reven_artwork_cache")
        application.cacheDir.listFiles()?.forEach { child ->
            if (child.absolutePath != artCacheDir.absolutePath) {
                clearedBytes += dirSizeBytes(child)
                runCatching { child.deleteRecursively() }
            }
        }
        return clearedBytes
    }

    private fun dirSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L
    }
}

class RevenApplication : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        val perfConfig = DevicePerformanceMonitor.resolveConfig(
            capabilities = container.deviceCapabilities,
            settings = PlaybackSettings(),
        )
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(perfConfig.coilMemoryCachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("reven_artwork_cache"))
                    .maxSizeBytes(perfConfig.coilDiskCacheMb * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(perfConfig.useRgb565Decoding)
            .crossfade(!perfConfig.reducedTransitions)
            .respectCacheHeaders(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            runCatching { imageLoader.memoryCache?.clear() }
            clearArtworkAccentCache()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { imageLoader.memoryCache?.clear() }
        clearArtworkAccentCache()
    }
}
