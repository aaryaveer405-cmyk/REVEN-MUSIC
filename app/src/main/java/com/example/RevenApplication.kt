package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.RevenDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AudiusProvider
import com.example.data.remote.CatalogEngine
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
import com.example.data.repository.RevenRepository
import com.example.player.RevenDownloadManager
import com.example.player.RevenPlayerController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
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

    val playlistImporter: PlaylistImporter by lazy {
        PlaylistImporter(
            context = application,
            okHttpClient = okHttpClient,
            catalogEngine = catalogEngine,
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
        )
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
        // Low-end device friendly bounded image cache
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("reven_artwork_cache"))
                    .maxSizeBytes(80L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
    }
}
