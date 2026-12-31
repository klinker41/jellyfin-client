package com.makd.afinity.player

import android.app.Application
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.makd.afinity.data.models.audiobook.AudioTrack
import com.makd.afinity.data.models.audiobook.BookChapter
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlaybackManager
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.JellyfinAudiobookSession
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AudiobookAwarePlayerTest {

    private lateinit var exo: ExoPlayer
    private lateinit var absPlayer: AudiobookshelfPlayer
    private lateinit var playbackManager: AudiobookshelfPlaybackManager
    private var audiobookActive = true
    private var chapterButtonChanges = 0
    private lateinit var player: AudiobookAwarePlayer

    private val chapters =
        listOf(
            BookChapter(id = 0, start = 0.0, end = 100.0, title = "One"),
            BookChapter(id = 1, start = 100.0, end = 250.0, title = "Two"),
            BookChapter(id = 2, start = 250.0, end = 300.0, title = "Three"),
        )
    private val tracks =
        listOf(
            AudioTrack(index = 0, startOffset = 0.0, duration = 180.0),
            AudioTrack(index = 1, startOffset = 180.0, duration = 120.0),
        )
    private val baseCommands =
        Player.Commands.Builder()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .build()

    @Before
    fun setUp() {
        exo = mockk(relaxed = true)
        absPlayer = mockk(relaxed = true)
        playbackManager = AudiobookshelfPlaybackManager()
        audiobookActive = true
        chapterButtonChanges = 0

        every { exo.mediaItemCount } returns tracks.size
        every { exo.currentMediaItemIndex } returns 0
        every { exo.currentPosition } returns 120_000L
        every { exo.duration } returns 180_000L
        every { exo.bufferedPosition } returns 160_000L
        every { exo.bufferedPercentage } returns 88
        every { exo.availableCommands } returns baseCommands
        every { exo.maxSeekToPreviousPosition } returns 3_000L
        every { exo.mediaMetadata } returns MediaMetadata.EMPTY

        player =
            AudiobookAwarePlayer(
                exo = exo,
                absPlayer = absPlayer,
                absPlaybackManager = playbackManager,
                isAudiobookActive = { audiobookActive },
                onChapterButtonsChanged = { chapterButtonChanges++ },
            )
    }

    private fun startSession(sessionChapters: List<BookChapter> = chapters) {
        playbackManager.setJellyfinSession(
            JellyfinAudiobookSession(
                sessionId = "session-1",
                bookId = UUID.randomUUID().toString(),
                title = "Book",
                author = "Author",
                coverUrl = null,
                tracks = tracks,
                chapters = sessionChapters,
                partIds = listOf(UUID.randomUUID(), UUID.randomUUID()),
                partRuntimeTicks = listOf(1_800_000_000L, 1_200_000_000L),
            ),
        )
    }

    @Test
    fun reportsChapterRelativePositionsAndDuration() {
        startSession()

        assertEquals(20_000L, player.currentPosition)
        assertEquals(20_000L, player.contentPosition)
        assertEquals(150_000L, player.duration)
        assertEquals(150_000L, player.contentDuration)
        assertEquals(60_000L, player.bufferedPosition)
        assertEquals(60_000L, player.contentBufferedPosition)
        assertEquals(40, player.bufferedPercentage)
    }

    @Test
    fun updatesAvailableCommandsForMiddleAndLastChapters() {
        startSession()

        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))

        every { exo.currentMediaItemIndex } returns 1
        every { exo.currentPosition } returns 80_000L

        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
        assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
    }

    @Test
    fun seeksWithinAndAcrossChaptersViaAbsPlayer() {
        startSession()

        player.seekTo(50_000L)
        verify { absPlayer.onExternalSeek() }
        verify { absPlayer.seekOn(exo, 150.0) }

        player.seekToPrevious()
        verify { absPlayer.seekOn(exo, 100.0) }

        every { exo.currentPosition } returns 102_000L
        player.seekToPrevious()
        verify { absPlayer.seekOn(exo, 0.0) }

        every { exo.currentPosition } returns 120_000L
        player.seekToNext()
        verify { absPlayer.seekOn(exo, 250.0) }
    }

    @Test
    fun delegatesDirectlyWhenInactiveOrWithoutChapters() {
        startSession(sessionChapters = emptyList())

        assertEquals(120_000L, player.currentPosition)
        assertEquals(180_000L, player.duration)
        assertEquals(160_000L, player.bufferedPosition)
        assertEquals(88, player.bufferedPercentage)
        player.seekTo(45_000L)
        verify { exo.seekTo(45_000L) }
        verify(exactly = 0) { absPlayer.seekOn(any(), any()) }

        startSession()
        audiobookActive = false
        assertEquals(120_000L, player.currentPosition)
        assertEquals(180_000L, player.duration)
    }

    @Test
    fun refreshChapterNotifiesListenersAndTracksLastChapterButtonTransitions() {
        val listener = mockk<Player.Listener>(relaxed = true)
        player.addListener(listener)
        startSession()

        player.refreshChapter()
        assertEquals(1, chapterButtonChanges)
        verify(exactly = 1) { listener.onMediaMetadataChanged(any()) }
        verify(exactly = 1) { listener.onAvailableCommandsChanged(any()) }

        // Still in the same chapter window: no redundant notifications.
        player.refreshChapter()
        assertEquals(1, chapterButtonChanges)
        verify(exactly = 1) { listener.onAvailableCommandsChanged(any()) }

        // Moving to the last chapter flips nextStart from non-null to null.
        every { exo.currentMediaItemIndex } returns 1
        every { exo.currentPosition } returns 80_000L
        player.refreshChapter()
        assertEquals(2, chapterButtonChanges)
        verify(exactly = 2) { listener.onMediaMetadataChanged(any()) }
        verify(exactly = 2) { listener.onAvailableCommandsChanged(any()) }

        player.removeListener(listener)
    }
}
