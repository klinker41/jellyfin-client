package com.makd.afinity.data.repository

import com.makd.afinity.data.models.livetv.LiveTvViewOptions
import com.makd.afinity.data.models.player.SurroundPassthrough
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {

    suspend fun setStringPreference(key: String, value: String?)

    suspend fun getStringPreference(key: String): String?

    suspend fun setReaderVerticalScroll(enabled: Boolean)

    suspend fun getReaderVerticalScroll(): Boolean

    suspend fun setReaderRightToLeft(enabled: Boolean)

    suspend fun getReaderRightToLeft(): Boolean

    suspend fun setVideoQualityWifi(bitrate: Int)

    suspend fun getVideoQualityWifi(): Int

    fun getVideoQualityWifiFlow(): Flow<Int>

    suspend fun setVideoQualityCellular(bitrate: Int)

    suspend fun getVideoQualityCellular(): Int

    fun getVideoQualityCellularFlow(): Flow<Int>

    suspend fun setTranscodeMaxAudioChannels(channels: Int)

    suspend fun getTranscodeMaxAudioChannels(): Int

    fun getTranscodeMaxAudioChannelsFlow(): Flow<Int>

    suspend fun setAllowHdrPassthrough(allow: Boolean)

    suspend fun getAllowHdrPassthrough(): Boolean

    fun getAllowHdrPassthroughFlow(): Flow<Boolean>

    suspend fun setMusicQualityWifi(bitrate: Int)

    suspend fun getMusicQualityWifi(): Int

    fun getMusicQualityWifiFlow(): Flow<Int>

    suspend fun setMusicQualityCellular(bitrate: Int)

    suspend fun getMusicQualityCellular(): Int

    fun getMusicQualityCellularFlow(): Flow<Int>

    suspend fun setNeverTranscode(never: Boolean)

    suspend fun getNeverTranscode(): Boolean

    fun getNeverTranscodeFlow(): Flow<Boolean>

    suspend fun setMusicNeverTranscode(never: Boolean)

    fun getMusicNeverTranscodeFlow(): Flow<Boolean>

    suspend fun setRememberPlayHistory(enabled: Boolean)

    suspend fun getRememberPlayHistory(): Boolean

    fun getRememberPlayHistoryFlow(): Flow<Boolean>

    suspend fun setSyncPlayHistory(enabled: Boolean)

    suspend fun getSyncPlayHistory(): Boolean

    fun getSyncPlayHistoryFlow(): Flow<Boolean>

    suspend fun setPreferredAudioLanguage(language: String)

    suspend fun getPreferredAudioLanguage(): String

    fun getPreferredAudioLanguageFlow(): Flow<String>

    suspend fun setSurroundPassthrough(mode: SurroundPassthrough)

    fun getSurroundPassthroughFlow(): Flow<SurroundPassthrough>

    suspend fun setPreferredSubtitleLanguage(language: String)

    suspend fun getPreferredSubtitleLanguage(): String

    fun getPreferredSubtitleLanguageFlow(): Flow<String>

    suspend fun setSubtitleModeOverride(mode: String)

    suspend fun getSubtitleModeOverride(): String

    fun getSubtitleModeOverrideFlow(): Flow<String>

    suspend fun setPreferSdhSubtitles(enabled: Boolean)

    suspend fun getPreferSdhSubtitles(): Boolean

    fun getPreferSdhSubtitlesFlow(): Flow<Boolean>

    suspend fun setImageCacheEnabled(enabled: Boolean)

    suspend fun getImageCacheEnabled(): Boolean

    suspend fun setImageCacheSizeMb(sizeMb: Int)

    suspend fun getImageCacheSizeMb(): Int

    suspend fun getNavFavoritesCount(serverId: String, userId: String): Int?

    suspend fun setNavFavoritesCount(serverId: String, userId: String, count: Int)

    suspend fun getNavHasLiveTv(serverId: String, userId: String): Boolean?

    suspend fun setNavHasLiveTv(serverId: String, userId: String, hasLiveTv: Boolean)

    suspend fun setVideoCacheSizeMb(sizeMb: Int)

    suspend fun getVideoCacheSizeMb(): Int

    suspend fun setLiveTvViewOptions(options: LiveTvViewOptions)

    fun getLiveTvViewOptionsFlow(): Flow<LiveTvViewOptions>

    suspend fun setDownloadOverWifiOnly(wifiOnly: Boolean)

    suspend fun getDownloadOverWifiOnly(): Boolean

    fun getDownloadWifiOnlyFlow(): Flow<Boolean>

    suspend fun setVideoDownloadQuality(bitrate: Int)

    suspend fun getVideoDownloadQuality(): Int

    suspend fun setMusicDownloadQuality(bitrate: Int)

    suspend fun getMusicDownloadQuality(): Int

    fun getMusicDownloadQualityFlow(): Flow<Int>

    suspend fun setMaxDownloads(maxDownloads: Int)

    suspend fun getMaxDownloads(): Int

    suspend fun setDownloadStorageVolumeId(volumeId: String)

    suspend fun getDownloadStorageVolumeId(): String

    suspend fun setOfflineMode(enabled: Boolean)

    suspend fun getOfflineMode(): Boolean

    fun getOfflineModeFlow(): Flow<Boolean>

    suspend fun setNotificationPermissionDeclined(declined: Boolean)

    suspend fun getNotificationPermissionDeclined(): Boolean

    suspend fun setBackStartsScreensaver(enabled: Boolean)

    fun getBackStartsScreensaverFlow(): Flow<Boolean>

    suspend fun setCastHevcEnabled(enabled: Boolean)

    suspend fun getCastHevcEnabled(): Boolean

    fun getCastHevcEnabledFlow(): Flow<Boolean>

    suspend fun setCastMaxBitrate(bitrate: Int)

    suspend fun getCastMaxBitrate(): Int

    fun getCastMaxBitrateFlow(): Flow<Int>

    suspend fun setBufferSizeMb(sizeMb: Int)

    suspend fun getBufferSizeMb(): Int

    fun getBufferSizeMbFlow(): Flow<Int>
}
