package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.RevenConfig
import com.example.domain.model.AudioQuality
import com.example.domain.model.FontPreference
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlayerStyle
import com.example.domain.model.ThemePreference
import com.example.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.revenDataStore: DataStore<Preferences> by preferencesDataStore(name = "reven_prefs")

class UserPreferencesRepository(private val context: Context) {

    private val fastPrefs = context.getSharedPreferences("reven_fast_prefs", Context.MODE_PRIVATE)

    fun isOnboardingDoneSync(): Boolean {
        return fastPrefs.getBoolean("onboarding_done", false)
    }

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val LISTENER_ID = stringPreferencesKey("listener_id")
        val AVATAR_URI = stringPreferencesKey("avatar_uri")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val TERMS_VERSION = intPreferencesKey("terms_version")
        val CREATED_AT_MS = longPreferencesKey("created_at_ms")

        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val FADE_PLAY_PAUSE = booleanPreferencesKey("fade_play_pause")
        val AUTOPLAY_ENABLED = booleanPreferencesKey("autoplay_enabled")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val PERFORMANCE_PROFILE = stringPreferencesKey("performance_profile")
        val REDUCE_BLUR_EFFECTS = booleanPreferencesKey("reduce_blur_effects")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val THEME_PREF = stringPreferencesKey("theme_pref")
        val FONT_PREF = stringPreferencesKey("font_pref")
        val PLAYER_STYLE = stringPreferencesKey("player_style")
        val WIFI_ONLY_DOWNLOAD = booleanPreferencesKey("wifi_only_download")
        val UPDATE_NOTIFS = booleanPreferencesKey("update_notifs")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val EQ_PRESET = intPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val LYRICS_AUTO_SCROLL = booleanPreferencesKey("lyrics_auto_scroll")
        val LYRICS_BLUR_INACTIVE = booleanPreferencesKey("lyrics_blur_inactive")

        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
        val DISMISSED_UPDATE_AT_MS = longPreferencesKey("dismissed_update_at_ms")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val CACHED_RELEASE_JSON = stringPreferencesKey("cached_release_json")
        val CACHED_RELEASE_ETAG = stringPreferencesKey("cached_release_etag")
        val CACHED_RELEASE_AT_MS = longPreferencesKey("cached_release_at_ms")

        val SAVED_QUEUE_IDS = stringPreferencesKey("saved_queue_ids")
        val SAVED_QUEUE_INDEX = intPreferencesKey("saved_queue_index")
        val SAVED_POSITION_MS = longPreferencesKey("saved_position_ms")
    }

    val userProfile: Flow<UserProfile> = context.revenDataStore.data.map { prefs ->
        val isDone = prefs[Keys.ONBOARDING_DONE] ?: fastPrefs.getBoolean("onboarding_done", false)
        UserProfile(
            name = prefs[Keys.USER_NAME].orEmpty(),
            listenerId = prefs[Keys.LISTENER_ID].orEmpty(),
            avatarUri = prefs[Keys.AVATAR_URI],
            onboardingCompleted = isDone,
            termsAcceptedVersion = prefs[Keys.TERMS_VERSION] ?: 0,
            joinedAtMs = prefs[Keys.CREATED_AT_MS] ?: 0L,
        )
    }

    val playbackSettings: Flow<PlaybackSettings> = context.revenDataStore.data.map { prefs ->
        val bandsRaw = prefs[Keys.EQ_BANDS].orEmpty()
        val bands = if (bandsRaw.isBlank()) {
            emptyList()
        } else {
            bandsRaw.split(",").mapNotNull { it.toIntOrNull() }
        }
        PlaybackSettings(
            audioQuality = enumOrDefault(prefs[Keys.AUDIO_QUALITY], AudioQuality.HIGH),
            crossfadeSeconds = prefs[Keys.CROSSFADE_SEC] ?: 4,
            fadeOnPlayPause = prefs[Keys.FADE_PLAY_PAUSE] ?: true,
            autoplayEnabled = prefs[Keys.AUTOPLAY_ENABLED] ?: true,
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            performanceProfile = enumOrDefault(prefs[Keys.PERFORMANCE_PROFILE], PerformanceProfile.AUTO),
            reduceBlurEffects = prefs[Keys.REDUCE_BLUR_EFFECTS] ?: false,
            batterySaver = prefs[Keys.BATTERY_SAVER] ?: false,
            themePreference = enumOrDefault(prefs[Keys.THEME_PREF], ThemePreference.DARK_OBSIDIAN),
            fontPreference = enumOrDefault(prefs[Keys.FONT_PREF], FontPreference.INTER_EDITORIAL),
            playerStyle = enumOrDefault(prefs[Keys.PLAYER_STYLE], PlayerStyle.MODERN),
            downloadOverWifiOnly = prefs[Keys.WIFI_ONLY_DOWNLOAD] ?: false,
            updateNotificationsEnabled = prefs[Keys.UPDATE_NOTIFS] ?: true,
            equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            eqPresetIndex = prefs[Keys.EQ_PRESET] ?: 0,
            eqBandLevels = bands,
            lyricsAutoScroll = prefs[Keys.LYRICS_AUTO_SCROLL] ?: true,
            lyricsBlurInactive = prefs[Keys.LYRICS_BLUR_INACTIVE] ?: true,
        )
    }

    val dismissedUpdateTag: Flow<String?> = context.revenDataStore.data.map { it[Keys.DISMISSED_UPDATE_TAG] }

    suspend fun acceptTerms() {
        context.revenDataStore.edit { it[Keys.TERMS_VERSION] = RevenConfig.TERMS_VERSION }
    }

    suspend fun saveProfile(name: String, listenerId: String, avatarUri: String?) {
        context.revenDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = name.trim()
            prefs[Keys.LISTENER_ID] = listenerId.ifBlank { generateListenerId() }
            if (avatarUri != null) {
                prefs[Keys.AVATAR_URI] = avatarUri
            }
            if ((prefs[Keys.CREATED_AT_MS] ?: 0L) == 0L) {
                prefs[Keys.CREATED_AT_MS] = System.currentTimeMillis()
            }
        }
    }

    suspend fun updateUserName(name: String) {
        val cleaned = name.trim()
        if (cleaned.isBlank()) return
        context.revenDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = cleaned
        }
    }

    suspend fun updateAvatar(avatarUri: String?) {
        context.revenDataStore.edit { prefs ->
            if (avatarUri == null) prefs.remove(Keys.AVATAR_URI) else prefs[Keys.AVATAR_URI] = avatarUri
        }
    }

    suspend fun completeOnboarding() {
        fastPrefs.edit().putBoolean("onboarding_done", true).apply()
        context.revenDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_DONE] = true
            if ((prefs[Keys.CREATED_AT_MS] ?: 0L) == 0L) {
                prefs[Keys.CREATED_AT_MS] = System.currentTimeMillis()
            }
        }
    }

    suspend fun updatePlaybackSettings(transform: (PlaybackSettings) -> PlaybackSettings) {
        val current = playbackSettings.first()
        val updated = transform(current)
        context.revenDataStore.edit { prefs ->
            prefs[Keys.AUDIO_QUALITY] = updated.audioQuality.name
            prefs[Keys.CROSSFADE_SEC] = updated.crossfadeSeconds.coerceIn(0, 12)
            prefs[Keys.FADE_PLAY_PAUSE] = updated.fadeOnPlayPause
            prefs[Keys.AUTOPLAY_ENABLED] = updated.autoplayEnabled
            prefs[Keys.GAPLESS_PLAYBACK] = updated.gaplessPlayback
            prefs[Keys.REDUCED_MOTION] = updated.reducedMotion
            prefs[Keys.PERFORMANCE_PROFILE] = updated.performanceProfile.name
            prefs[Keys.REDUCE_BLUR_EFFECTS] = updated.reduceBlurEffects
            prefs[Keys.BATTERY_SAVER] = updated.batterySaver
            prefs[Keys.THEME_PREF] = updated.themePreference.name
            prefs[Keys.FONT_PREF] = updated.fontPreference.name
            prefs[Keys.PLAYER_STYLE] = updated.playerStyle.name
            prefs[Keys.WIFI_ONLY_DOWNLOAD] = updated.downloadOverWifiOnly
            prefs[Keys.UPDATE_NOTIFS] = updated.updateNotificationsEnabled
            prefs[Keys.EQ_ENABLED] = updated.equalizerEnabled
            prefs[Keys.BASS_BOOST] = updated.bassBoostStrength.coerceIn(0, 1000)
            prefs[Keys.EQ_PRESET] = updated.eqPresetIndex
            prefs[Keys.EQ_BANDS] = updated.eqBandLevels.joinToString(",")
            prefs[Keys.LYRICS_AUTO_SCROLL] = updated.lyricsAutoScroll
            prefs[Keys.LYRICS_BLUR_INACTIVE] = updated.lyricsBlurInactive
        }
    }

    suspend fun setDismissedUpdateTag(tag: String, dismissedAtMs: Long = System.currentTimeMillis()) {
        context.revenDataStore.edit {
            it[Keys.DISMISSED_UPDATE_TAG] = tag
            it[Keys.DISMISSED_UPDATE_AT_MS] = dismissedAtMs
        }
    }

    suspend fun getDismissedUpdateInfo(): Pair<String?, Long> {
        val prefs = context.revenDataStore.data.first()
        return prefs[Keys.DISMISSED_UPDATE_TAG] to (prefs[Keys.DISMISSED_UPDATE_AT_MS] ?: 0L)
    }

    suspend fun clearDismissedUpdate() {
        context.revenDataStore.edit {
            it.remove(Keys.DISMISSED_UPDATE_TAG)
            it.remove(Keys.DISMISSED_UPDATE_AT_MS)
        }
    }

    suspend fun saveCachedRelease(json: String, etag: String?, fetchedAtMs: Long = System.currentTimeMillis()) {
        context.revenDataStore.edit { prefs ->
            prefs[Keys.CACHED_RELEASE_JSON] = json
            if (etag.isNullOrBlank()) prefs.remove(Keys.CACHED_RELEASE_ETAG) else prefs[Keys.CACHED_RELEASE_ETAG] = etag
            prefs[Keys.CACHED_RELEASE_AT_MS] = fetchedAtMs
        }
    }

    suspend fun getCachedRelease(): Triple<String?, String?, Long> {
        val prefs = context.revenDataStore.data.first()
        return Triple(
            prefs[Keys.CACHED_RELEASE_JSON],
            prefs[Keys.CACHED_RELEASE_ETAG],
            prefs[Keys.CACHED_RELEASE_AT_MS] ?: 0L,
        )
    }

    suspend fun getLastUpdateCheckMs(): Long {
        return context.revenDataStore.data.first()[Keys.LAST_UPDATE_CHECK_MS] ?: 0L
    }

    suspend fun setLastUpdateCheckMs(timeMs: Long) {
        context.revenDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = timeMs }
    }

    suspend fun saveQueueSnapshot(trackIds: List<String>, currentIndex: Int, positionMs: Long) {
        context.revenDataStore.edit { prefs ->
            prefs[Keys.SAVED_QUEUE_IDS] = trackIds.joinToString("|")
            prefs[Keys.SAVED_QUEUE_INDEX] = currentIndex
            prefs[Keys.SAVED_POSITION_MS] = positionMs
        }
    }

    suspend fun getQueueSnapshot(): Triple<List<String>, Int, Long> {
        val prefs = context.revenDataStore.data.first()
        val raw = prefs[Keys.SAVED_QUEUE_IDS].orEmpty()
        val ids = if (raw.isBlank()) emptyList() else raw.split("|").filter { it.isNotBlank() }
        val index = prefs[Keys.SAVED_QUEUE_INDEX] ?: -1
        val pos = prefs[Keys.SAVED_POSITION_MS] ?: 0L
        return Triple(ids, index, pos)
    }

    companion object {
        fun generateListenerId(): String {
            val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
            return "RVN-$suffix"
        }

        private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
            if (raw == null) return default
            return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
        }
    }
}
