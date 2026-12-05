package com.makd.afinity.data.repository.impl

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.makd.afinity.data.models.livetv.ChannelSortOrder
import com.makd.afinity.data.models.livetv.LiveTvViewOptions
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.models.player.VideoQuality
import com.makd.afinity.player.common.TrackSelection
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreferencesRepositoryImplTest {

    @get:Rule val tempFolder = TemporaryFolder()

    private fun createRepo(name: String): Pair<PreferencesRepositoryImpl, CoroutineScope> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempFolder.root, "$name.preferences_pb") },
            )
        return PreferencesRepositoryImpl(dataStore) to scope
    }

    @Test
    fun `defaults match documented baseline before any writes`() =
        runTest(timeout = 30.seconds) {
            val (repo, scope) = createRepo("defaults")
            try {
                assertFalse(repo.getNeverTranscode())
                assertFalse(repo.getOfflineMode())
                assertTrue(repo.getAllowHdrPassthrough())
                assertEquals(64, repo.getBufferSizeMb())
                assertEquals(VideoQuality.ORIGINAL_BITRATE, repo.getVideoQualityWifi())
                assertEquals(MusicQuality.ORIGINAL_BITRATE, repo.getMusicQualityWifi())
                assertEquals(16_000_000, repo.getCastMaxBitrate())
                assertFalse(repo.getCastHevcEnabled())
                assertEquals(
                    TrackSelection.FOLLOW_SERVER_LANGUAGE,
                    repo.getPreferredAudioLanguage(),
                )
                assertEquals(
                    TrackSelection.FOLLOW_SERVER_LANGUAGE,
                    repo.getPreferredSubtitleLanguage(),
                )
                assertEquals("", repo.getSubtitleModeOverride())
                assertFalse(repo.getPreferSdhSubtitles())
                assertTrue(repo.getDownloadOverWifiOnly())
                assertEquals(3, repo.getMaxDownloads())
                assertEquals("primary", repo.getDownloadStorageVolumeId())
                assertTrue(repo.getImageCacheEnabled())
                assertEquals(512, repo.getImageCacheSizeMb())
                assertEquals(1024, repo.getVideoCacheSizeMb())
                assertFalse(repo.getReaderVerticalScroll())
                assertFalse(repo.getReaderRightToLeft())
                assertNull(repo.getNavFavoritesCount("srv-1", "usr-1"))
                assertNull(repo.getNavHasLiveTv("srv-1", "usr-1"))
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun `playback, download, reader, and per-account scoped keys round-trip across reads and flows`() =
        runTest(timeout = 30.seconds) {
            val (repo, scope) = createRepo("roundtrip")
            try {
                repo.setNeverTranscode(true)
                repo.setAllowHdrPassthrough(false)
                repo.setBufferSizeMb(128)
                repo.setVideoQualityWifi(8_000_000)
                repo.setVideoQualityCellular(4_000_000)
                repo.setTranscodeMaxAudioChannels(2)
                repo.setPreferredAudioLanguage("jpn")
                repo.setPreferredSubtitleLanguage("eng")
                repo.setSubtitleModeOverride("Always")
                repo.setPreferSdhSubtitles(true)
                repo.setCastHevcEnabled(true)
                repo.setCastMaxBitrate(20_000_000)
                repo.setImageCacheEnabled(false)
                repo.setImageCacheSizeMb(256)
                repo.setVideoCacheSizeMb(2048)
                repo.setReaderVerticalScroll(true)
                repo.setReaderRightToLeft(true)

                assertTrue(repo.getNeverTranscode())
                assertFalse(repo.getAllowHdrPassthroughFlow().first())
                assertEquals(128, repo.getBufferSizeMbFlow().first())
                assertEquals(8_000_000, repo.getVideoQualityWifiFlow().first())
                assertEquals(4_000_000, repo.getVideoQualityCellularFlow().first())
                assertEquals(2, repo.getTranscodeMaxAudioChannelsFlow().first())
                assertEquals("jpn", repo.getPreferredAudioLanguage())
                assertEquals("eng", repo.getPreferredSubtitleLanguageFlow().first())
                assertEquals("Always", repo.getSubtitleModeOverrideFlow().first())
                assertTrue(repo.getPreferSdhSubtitlesFlow().first())
                assertTrue(repo.getCastHevcEnabledFlow().first())
                assertEquals(20_000_000, repo.getCastMaxBitrateFlow().first())
                assertFalse(repo.getImageCacheEnabled())
                assertEquals(256, repo.getImageCacheSizeMb())
                assertEquals(2048, repo.getVideoCacheSizeMb())
                assertTrue(repo.getReaderVerticalScroll())
                assertTrue(repo.getReaderRightToLeft())

                val liveTvOptions =
                    LiveTvViewOptions(
                        channelSort = ChannelSortOrder.NAME,
                        favoritesFirst = false,
                        favoritesOnly = true,
                    )
                repo.setLiveTvViewOptions(liveTvOptions)
                assertEquals(liveTvOptions, repo.getLiveTvViewOptionsFlow().first())

                repo.setDownloadOverWifiOnly(false)
                repo.setMaxDownloads(5)
                repo.setDownloadStorageVolumeId("sd-1")
                assertFalse(repo.getDownloadOverWifiOnly())
                assertEquals(5, repo.getMaxDownloads())
                assertEquals("sd-1", repo.getDownloadStorageVolumeId())

                // Scoped per serverId & userId keys remain isolated between accounts
                repo.setNavFavoritesCount("srv-1", "usr-1", 17)
                repo.setNavHasLiveTv("srv-1", "usr-1", true)
                assertEquals(17, repo.getNavFavoritesCount("srv-1", "usr-1"))
                assertEquals(true, repo.getNavHasLiveTv("srv-1", "usr-1"))
                assertNull(repo.getNavFavoritesCount("srv-1", "usr-2"))
                assertNull(repo.getNavHasLiveTv("srv-1", "usr-2"))
            } finally {
                scope.cancel()
            }
        }
}
