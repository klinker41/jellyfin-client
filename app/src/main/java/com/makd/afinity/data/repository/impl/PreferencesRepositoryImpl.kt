package com.makd.afinity.data.repository.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.makd.afinity.data.models.livetv.ChannelSortOrder
import com.makd.afinity.data.models.livetv.GuideIndicator
import com.makd.afinity.data.models.livetv.LiveTvViewOptions
import com.makd.afinity.data.models.livetv.ProgramCategory
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.models.player.SurroundPassthrough
import com.makd.afinity.data.models.player.VideoQuality
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.di.AppPreferences
import com.makd.afinity.player.common.TrackSelection
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class PreferencesRepositoryImpl
@Inject
constructor(@param:AppPreferences private val dataStore: DataStore<Preferences>) :
    PreferencesRepository {

    private object Keys {
        val READER_VERTICAL_SCROLL = booleanPreferencesKey("reader_vertical_scroll")
        val READER_RIGHT_TO_LEFT = booleanPreferencesKey("reader_right_to_left")

        val VIDEO_QUALITY_WIFI = intPreferencesKey("video_quality_wifi")
        val VIDEO_QUALITY_CELLULAR = intPreferencesKey("video_quality_cellular")
        val TRANSCODE_MAX_AUDIO_CHANNELS = intPreferencesKey("transcode_max_audio_channels")
        val ALLOW_HDR_PASSTHROUGH = booleanPreferencesKey("allow_hdr_passthrough")
        val NEVER_TRANSCODE = booleanPreferencesKey("never_transcode")
        val MUSIC_QUALITY_WIFI = intPreferencesKey("music_quality_wifi")
        val MUSIC_QUALITY_CELLULAR = intPreferencesKey("music_quality_cellular")
        val MUSIC_NEVER_TRANSCODE = booleanPreferencesKey("music_never_transcode")
        val REMEMBER_PLAY_HISTORY = booleanPreferencesKey("remember_play_history")
        val SYNC_PLAY_HISTORY = booleanPreferencesKey("sync_play_history")

        val IMAGE_CACHE_ENABLED = booleanPreferencesKey("image_cache_enabled")
        val IMAGE_CACHE_SIZE_MB = intPreferencesKey("image_cache_size_mb")
        val VIDEO_CACHE_SIZE_MB = intPreferencesKey("video_cache_size_mb")

        val LIVE_TV_CHANNEL_SORT = stringPreferencesKey("livetv_channel_sort")
        val LIVE_TV_FAVORITES_FIRST = booleanPreferencesKey("livetv_favorites_first")
        val LIVE_TV_FAVORITES_ONLY = booleanPreferencesKey("livetv_favorites_only")
        val LIVE_TV_GUIDE_CATEGORIES = stringPreferencesKey("livetv_guide_categories")
        val LIVE_TV_COLOR_CODED_BACKGROUNDS =
            booleanPreferencesKey("livetv_color_coded_backgrounds")
        val LIVE_TV_GUIDE_INDICATORS = stringPreferencesKey("livetv_guide_indicators")

        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val VIDEO_DOWNLOAD_QUALITY = intPreferencesKey("video_download_quality")
        val MUSIC_DOWNLOAD_QUALITY = intPreferencesKey("music_download_quality")
        val MAX_DOWNLOADS = intPreferencesKey("max_downloads")
        val DOWNLOAD_STORAGE_VOLUME_ID = stringPreferencesKey("download_storage_volume_id")

        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")

        val SURROUND_PASSTHROUGH = stringPreferencesKey("surround_passthrough")
        val PREFERRED_AUDIO_LANGUAGE = stringPreferencesKey("preferred_audio_language")
        val PREFERRED_SUBTITLE_LANGUAGE = stringPreferencesKey("preferred_subtitle_language")
        val SUBTITLE_MODE_OVERRIDE = stringPreferencesKey("subtitle_mode_override")
        val PREFER_SDH_SUBTITLES = booleanPreferencesKey("prefer_sdh_subtitles")

        val NOTIFICATION_PERMISSION_DECLINED =
            booleanPreferencesKey("notification_permission_declined")
        val BACK_STARTS_SCREENSAVER = booleanPreferencesKey("back_starts_screensaver")

        val CAST_HEVC_ENABLED = booleanPreferencesKey("cast_hevc_enabled")
        val CAST_MAX_BITRATE = intPreferencesKey("cast_max_bitrate")
        val BUFFER_SIZE_MB = intPreferencesKey("buffer_size_mb")
    }

    override suspend fun setStringPreference(key: String, value: String?) {
        val prefKey = stringPreferencesKey(key)
        dataStore.edit { preferences ->
            if (value == null) preferences.remove(prefKey) else preferences[prefKey] = value
        }
    }

    override suspend fun getStringPreference(key: String): String? {
        return dataStore.data.first()[stringPreferencesKey(key)]
    }

    override suspend fun setReaderVerticalScroll(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.READER_VERTICAL_SCROLL] = enabled }
    }

    override suspend fun getReaderVerticalScroll(): Boolean {
        return dataStore.data.first()[Keys.READER_VERTICAL_SCROLL] ?: false
    }

    override suspend fun setReaderRightToLeft(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.READER_RIGHT_TO_LEFT] = enabled }
    }

    override suspend fun getReaderRightToLeft(): Boolean {
        return dataStore.data.first()[Keys.READER_RIGHT_TO_LEFT] ?: false
    }

    override suspend fun setVideoQualityWifi(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.VIDEO_QUALITY_WIFI] = bitrate }
    }

    override suspend fun getVideoQualityWifi(): Int {
        return dataStore.data.first()[Keys.VIDEO_QUALITY_WIFI] ?: VideoQuality.ORIGINAL_BITRATE
    }

    override fun getVideoQualityWifiFlow(): Flow<Int> {
        return dataStore.data.map { it[Keys.VIDEO_QUALITY_WIFI] ?: VideoQuality.ORIGINAL_BITRATE }
    }

    override suspend fun setVideoQualityCellular(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.VIDEO_QUALITY_CELLULAR] = bitrate }
    }

    override suspend fun getVideoQualityCellular(): Int {
        return dataStore.data.first()[Keys.VIDEO_QUALITY_CELLULAR] ?: VideoQuality.ORIGINAL_BITRATE
    }

    override fun getVideoQualityCellularFlow(): Flow<Int> {
        return dataStore.data.map {
            it[Keys.VIDEO_QUALITY_CELLULAR] ?: VideoQuality.ORIGINAL_BITRATE
        }
    }

    override suspend fun setTranscodeMaxAudioChannels(channels: Int) {
        dataStore.edit { preferences -> preferences[Keys.TRANSCODE_MAX_AUDIO_CHANNELS] = channels }
    }

    override suspend fun getTranscodeMaxAudioChannels(): Int {
        return dataStore.data.first()[Keys.TRANSCODE_MAX_AUDIO_CHANNELS] ?: 6
    }

    override fun getTranscodeMaxAudioChannelsFlow(): Flow<Int> {
        return dataStore.data.map { it[Keys.TRANSCODE_MAX_AUDIO_CHANNELS] ?: 6 }
    }

    override suspend fun setAllowHdrPassthrough(allow: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.ALLOW_HDR_PASSTHROUGH] = allow }
    }

    override suspend fun getAllowHdrPassthrough(): Boolean {
        return dataStore.data.first()[Keys.ALLOW_HDR_PASSTHROUGH] ?: true
    }

    override fun getAllowHdrPassthroughFlow(): Flow<Boolean> {
        return dataStore.data.map { it[Keys.ALLOW_HDR_PASSTHROUGH] ?: true }
    }

    override suspend fun setMusicQualityWifi(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.MUSIC_QUALITY_WIFI] = bitrate }
    }

    override suspend fun getMusicQualityWifi(): Int {
        return dataStore.data.first()[Keys.MUSIC_QUALITY_WIFI] ?: MusicQuality.ORIGINAL_BITRATE
    }

    override fun getMusicQualityWifiFlow(): Flow<Int> {
        return dataStore.data.map { it[Keys.MUSIC_QUALITY_WIFI] ?: MusicQuality.ORIGINAL_BITRATE }
    }

    override suspend fun setMusicQualityCellular(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.MUSIC_QUALITY_CELLULAR] = bitrate }
    }

    override suspend fun getMusicQualityCellular(): Int {
        return dataStore.data.first()[Keys.MUSIC_QUALITY_CELLULAR]
            ?: MusicQuality.CELLULAR_DEFAULT_BITRATE
    }

    override fun getMusicQualityCellularFlow(): Flow<Int> {
        return dataStore.data.map {
            it[Keys.MUSIC_QUALITY_CELLULAR] ?: MusicQuality.CELLULAR_DEFAULT_BITRATE
        }
    }

    override suspend fun setNeverTranscode(never: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.NEVER_TRANSCODE] = never }
    }

    override suspend fun getNeverTranscode(): Boolean {
        return dataStore.data.first()[Keys.NEVER_TRANSCODE] ?: false
    }

    override fun getNeverTranscodeFlow(): Flow<Boolean> {
        return dataStore.data.map { it[Keys.NEVER_TRANSCODE] ?: false }
    }

    override suspend fun setMusicNeverTranscode(never: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.MUSIC_NEVER_TRANSCODE] = never }
    }

    override fun getMusicNeverTranscodeFlow(): Flow<Boolean> {
        return dataStore.data.map { it[Keys.MUSIC_NEVER_TRANSCODE] ?: false }
    }

    override suspend fun setRememberPlayHistory(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.REMEMBER_PLAY_HISTORY] = enabled }
    }

    override suspend fun getRememberPlayHistory(): Boolean {
        return dataStore.data.first()[Keys.REMEMBER_PLAY_HISTORY] ?: true
    }

    override fun getRememberPlayHistoryFlow(): Flow<Boolean> {
        return dataStore.data.map { it[Keys.REMEMBER_PLAY_HISTORY] ?: true }
    }

    override suspend fun setSyncPlayHistory(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.SYNC_PLAY_HISTORY] = enabled }
    }

    override suspend fun getSyncPlayHistory(): Boolean {
        return dataStore.data.first()[Keys.SYNC_PLAY_HISTORY] ?: true
    }

    override fun getSyncPlayHistoryFlow(): Flow<Boolean> {
        return dataStore.data.map { it[Keys.SYNC_PLAY_HISTORY] ?: true }
    }

    override suspend fun setLiveTvViewOptions(options: LiveTvViewOptions) {
        dataStore.edit { preferences ->
            preferences[Keys.LIVE_TV_CHANNEL_SORT] = options.channelSort.value
            preferences[Keys.LIVE_TV_FAVORITES_FIRST] = options.favoritesFirst
            preferences[Keys.LIVE_TV_FAVORITES_ONLY] = options.favoritesOnly
            preferences[Keys.LIVE_TV_GUIDE_CATEGORIES] =
                options.guideCategories.joinToString(",") { it.name.lowercase() }
            preferences[Keys.LIVE_TV_COLOR_CODED_BACKGROUNDS] = options.colorCodedBackgrounds
            preferences[Keys.LIVE_TV_GUIDE_INDICATORS] =
                options.indicators.joinToString(",") { it.value }
        }
    }

    override fun getLiveTvViewOptionsFlow(): Flow<LiveTvViewOptions> {
        return dataStore.data.map { preferences ->
            val defaults = LiveTvViewOptions()
            LiveTvViewOptions(
                channelSort =
                    preferences[Keys.LIVE_TV_CHANNEL_SORT]?.let { ChannelSortOrder.fromValue(it) }
                        ?: defaults.channelSort,
                favoritesFirst =
                    preferences[Keys.LIVE_TV_FAVORITES_FIRST] ?: defaults.favoritesFirst,
                favoritesOnly = preferences[Keys.LIVE_TV_FAVORITES_ONLY] ?: defaults.favoritesOnly,
                guideCategories =
                    preferences[Keys.LIVE_TV_GUIDE_CATEGORIES]
                        ?.split(",")
                        ?.mapNotNull { name ->
                            ProgramCategory.entries.find { it.name.lowercase() == name }
                        }
                        ?.toSet()
                        ?.ifEmpty { null } ?: defaults.guideCategories,
                colorCodedBackgrounds =
                    preferences[Keys.LIVE_TV_COLOR_CODED_BACKGROUNDS]
                        ?: defaults.colorCodedBackgrounds,
                indicators =
                    preferences[Keys.LIVE_TV_GUIDE_INDICATORS]
                        ?.split(",")
                        ?.mapNotNull { GuideIndicator.fromValue(it) }
                        ?.toSet() ?: defaults.indicators,
            )
        }
    }

    override suspend fun setDownloadOverWifiOnly(wifiOnly: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.DOWNLOAD_WIFI_ONLY] = wifiOnly }
    }

    override suspend fun getDownloadOverWifiOnly(): Boolean {
        return dataStore.data.first()[Keys.DOWNLOAD_WIFI_ONLY] ?: true
    }

    override fun getDownloadWifiOnlyFlow(): Flow<Boolean> =
        dataStore.data.map { it[Keys.DOWNLOAD_WIFI_ONLY] ?: true }

    override suspend fun setVideoDownloadQuality(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.VIDEO_DOWNLOAD_QUALITY] = bitrate }
    }

    override suspend fun getVideoDownloadQuality(): Int {
        return dataStore.data.first()[Keys.VIDEO_DOWNLOAD_QUALITY] ?: VideoQuality.ORIGINAL_BITRATE
    }

    override suspend fun setMusicDownloadQuality(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.MUSIC_DOWNLOAD_QUALITY] = bitrate }
    }

    override suspend fun getMusicDownloadQuality(): Int {
        return dataStore.data.first()[Keys.MUSIC_DOWNLOAD_QUALITY] ?: MusicQuality.ORIGINAL_BITRATE
    }

    override fun getMusicDownloadQualityFlow(): Flow<Int> =
        dataStore.data.map { it[Keys.MUSIC_DOWNLOAD_QUALITY] ?: MusicQuality.ORIGINAL_BITRATE }

    override suspend fun setMaxDownloads(maxDownloads: Int) {
        dataStore.edit { preferences -> preferences[Keys.MAX_DOWNLOADS] = maxDownloads }
    }

    override suspend fun getMaxDownloads(): Int {
        return dataStore.data.first()[Keys.MAX_DOWNLOADS] ?: 3
    }

    override suspend fun setDownloadStorageVolumeId(volumeId: String) {
        dataStore.edit { preferences -> preferences[Keys.DOWNLOAD_STORAGE_VOLUME_ID] = volumeId }
    }

    override suspend fun getDownloadStorageVolumeId(): String {
        return dataStore.data.first()[Keys.DOWNLOAD_STORAGE_VOLUME_ID] ?: "primary"
    }

    override suspend fun setOfflineMode(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.OFFLINE_MODE] = enabled }
    }

    override suspend fun getOfflineMode(): Boolean {
        return dataStore.data.first()[Keys.OFFLINE_MODE] ?: false
    }

    override fun getOfflineModeFlow(): Flow<Boolean> {
        return dataStore.data
            .map { preferences -> preferences[Keys.OFFLINE_MODE] ?: false }
            .distinctUntilChanged()
    }

    override suspend fun setNotificationPermissionDeclined(declined: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.NOTIFICATION_PERMISSION_DECLINED] = declined
        }
    }

    override suspend fun getNotificationPermissionDeclined(): Boolean {
        return dataStore.data.first()[Keys.NOTIFICATION_PERMISSION_DECLINED] ?: false
    }

    override suspend fun setBackStartsScreensaver(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.BACK_STARTS_SCREENSAVER] = enabled }
    }

    override fun getBackStartsScreensaverFlow(): Flow<Boolean> {
        return dataStore.data.map { preferences ->
            preferences[Keys.BACK_STARTS_SCREENSAVER] ?: true
        }
    }

    override suspend fun setCastHevcEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.CAST_HEVC_ENABLED] = enabled }
    }

    override suspend fun getCastHevcEnabled(): Boolean {
        return dataStore.data.first()[Keys.CAST_HEVC_ENABLED] ?: false
    }

    override fun getCastHevcEnabledFlow(): Flow<Boolean> {
        return dataStore.data.map { it[Keys.CAST_HEVC_ENABLED] ?: false }
    }

    override suspend fun setCastMaxBitrate(bitrate: Int) {
        dataStore.edit { preferences -> preferences[Keys.CAST_MAX_BITRATE] = bitrate }
    }

    override suspend fun getCastMaxBitrate(): Int {
        return dataStore.data.first()[Keys.CAST_MAX_BITRATE] ?: 16_000_000
    }

    override fun getCastMaxBitrateFlow(): Flow<Int> {
        return dataStore.data.map { it[Keys.CAST_MAX_BITRATE] ?: 16_000_000 }
    }

    override suspend fun setBufferSizeMb(sizeMb: Int) {
        dataStore.edit { preferences -> preferences[Keys.BUFFER_SIZE_MB] = sizeMb }
    }

    override suspend fun getBufferSizeMb(): Int {
        return dataStore.data.first()[Keys.BUFFER_SIZE_MB] ?: 64
    }

    override fun getBufferSizeMbFlow(): Flow<Int> {
        return dataStore.data.map { it[Keys.BUFFER_SIZE_MB] ?: 64 }
    }

    override suspend fun setPreferredAudioLanguage(language: String) {
        dataStore.edit { preferences -> preferences[Keys.PREFERRED_AUDIO_LANGUAGE] = language }
    }

    override suspend fun getPreferredAudioLanguage(): String {
        return dataStore.data.first()[Keys.PREFERRED_AUDIO_LANGUAGE]
            ?: TrackSelection.FOLLOW_SERVER_LANGUAGE
    }

    override fun getPreferredAudioLanguageFlow(): Flow<String> {
        return dataStore.data.map { preferences ->
            preferences[Keys.PREFERRED_AUDIO_LANGUAGE] ?: TrackSelection.FOLLOW_SERVER_LANGUAGE
        }
    }

    override suspend fun setSurroundPassthrough(mode: SurroundPassthrough) {
        dataStore.edit { preferences -> preferences[Keys.SURROUND_PASSTHROUGH] = mode.value }
    }

    override fun getSurroundPassthroughFlow(): Flow<SurroundPassthrough> {
        return dataStore.data.map { preferences ->
            preferences[Keys.SURROUND_PASSTHROUGH]?.let { SurroundPassthrough.fromValue(it) }
                ?: SurroundPassthrough.default
        }
    }

    override suspend fun setPreferredSubtitleLanguage(language: String) {
        dataStore.edit { preferences -> preferences[Keys.PREFERRED_SUBTITLE_LANGUAGE] = language }
    }

    override suspend fun getPreferredSubtitleLanguage(): String {
        return dataStore.data.first()[Keys.PREFERRED_SUBTITLE_LANGUAGE]
            ?: TrackSelection.FOLLOW_SERVER_LANGUAGE
    }

    override fun getPreferredSubtitleLanguageFlow(): Flow<String> {
        return dataStore.data.map { preferences ->
            preferences[Keys.PREFERRED_SUBTITLE_LANGUAGE] ?: TrackSelection.FOLLOW_SERVER_LANGUAGE
        }
    }

    override suspend fun setSubtitleModeOverride(mode: String) {
        dataStore.edit { preferences -> preferences[Keys.SUBTITLE_MODE_OVERRIDE] = mode }
    }

    override suspend fun getSubtitleModeOverride(): String {
        return dataStore.data.first()[Keys.SUBTITLE_MODE_OVERRIDE] ?: ""
    }

    override fun getSubtitleModeOverrideFlow(): Flow<String> {
        return dataStore.data.map { preferences -> preferences[Keys.SUBTITLE_MODE_OVERRIDE] ?: "" }
    }

    override suspend fun setPreferSdhSubtitles(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.PREFER_SDH_SUBTITLES] = enabled }
    }

    override suspend fun getPreferSdhSubtitles(): Boolean {
        return dataStore.data.first()[Keys.PREFER_SDH_SUBTITLES] ?: false
    }

    override fun getPreferSdhSubtitlesFlow(): Flow<Boolean> {
        return dataStore.data.map { preferences -> preferences[Keys.PREFER_SDH_SUBTITLES] ?: false }
    }

    override suspend fun setImageCacheEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.IMAGE_CACHE_ENABLED] = enabled }
    }

    override suspend fun getImageCacheEnabled(): Boolean {
        return dataStore.data.first()[Keys.IMAGE_CACHE_ENABLED] ?: true
    }

    override suspend fun setImageCacheSizeMb(sizeMb: Int) {
        dataStore.edit { preferences -> preferences[Keys.IMAGE_CACHE_SIZE_MB] = sizeMb }
    }

    override suspend fun getImageCacheSizeMb(): Int {
        return dataStore.data.first()[Keys.IMAGE_CACHE_SIZE_MB] ?: 512
    }

    private fun navFavoritesKey(serverId: String, userId: String) =
        intPreferencesKey("nav_favorites_count_${serverId}_$userId")

    override suspend fun getNavFavoritesCount(serverId: String, userId: String): Int? =
        dataStore.data.first()[navFavoritesKey(serverId, userId)]

    override suspend fun setNavFavoritesCount(serverId: String, userId: String, count: Int) {
        dataStore.edit { it[navFavoritesKey(serverId, userId)] = count }
    }

    private fun navHasLiveTvKey(serverId: String, userId: String) =
        booleanPreferencesKey("nav_has_live_tv_${serverId}_$userId")

    override suspend fun getNavHasLiveTv(serverId: String, userId: String): Boolean? =
        dataStore.data.first()[navHasLiveTvKey(serverId, userId)]

    override suspend fun setNavHasLiveTv(serverId: String, userId: String, hasLiveTv: Boolean) {
        dataStore.edit { it[navHasLiveTvKey(serverId, userId)] = hasLiveTv }
    }

    override suspend fun setVideoCacheSizeMb(sizeMb: Int) {
        dataStore.edit { preferences -> preferences[Keys.VIDEO_CACHE_SIZE_MB] = sizeMb }
    }

    override suspend fun getVideoCacheSizeMb(): Int {
        return dataStore.data.first()[Keys.VIDEO_CACHE_SIZE_MB] ?: 1024
    }
}
