package com.makd.afinity.player

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.legacy.MediaSessionCompat
import androidx.media3.session.legacy.MediaSessionManager as LegacyMediaSessionManager
import androidx.media3.session.legacy.PlaybackStateCompat
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.lang.reflect.Proxy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class NotificationScrubPolicyTest {

    private lateinit var context: Context
    private val controllerFutures = mutableListOf<ListenableFuture<MediaController>>()
    private var mediaSession: MediaSession? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        controllerFutures.forEach { MediaController.releaseFuture(it) }
        controllerFutures.clear()
        mediaSession?.release()
        mediaSession = null
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `shouldDisableNotificationScrubbing disables for ABS and Jellyfin podcasts only`() {
        assertTrue(
            shouldDisableNotificationScrubbing(
                AudioService.ActiveEngine.ABS,
                isPlayingJellyfinPodcast = false,
            ),
        )
        assertTrue(
            shouldDisableNotificationScrubbing(
                AudioService.ActiveEngine.ABS,
                isPlayingJellyfinPodcast = true,
            ),
        )
        assertTrue(
            shouldDisableNotificationScrubbing(
                AudioService.ActiveEngine.MUSIC,
                isPlayingJellyfinPodcast = true,
            ),
        )
        assertFalse(
            shouldDisableNotificationScrubbing(
                AudioService.ActiveEngine.MUSIC,
                isPlayingJellyfinPodcast = false,
            ),
        )
        assertFalse(
            shouldDisableNotificationScrubbing(
                AudioService.ActiveEngine.NONE,
                isPlayingJellyfinPodcast = false,
            ),
        )
        assertFalse(
            shouldDisableNotificationScrubbing(
                AudioService.ActiveEngine.NONE,
                isPlayingJellyfinPodcast = true,
            ),
        )
    }

    @Test
    fun `shouldRestrictControllerScrubbing restricts notification and external controllers only`() {
        val appPkg = "com.makd.afinity"
        assertTrue(
            shouldRestrictControllerScrubbing(
                isMediaNotificationController = true,
                controllerPackageName = appPkg,
                appPackageName = appPkg,
            ),
        )
        assertFalse(
            shouldRestrictControllerScrubbing(
                isMediaNotificationController = false,
                controllerPackageName = appPkg,
                appPackageName = appPkg,
            ),
        )
        assertTrue(
            shouldRestrictControllerScrubbing(
                isMediaNotificationController = false,
                controllerPackageName = "com.android.systemui",
                appPackageName = appPkg,
            ),
        )
        assertTrue(
            shouldRestrictControllerScrubbing(
                isMediaNotificationController = false,
                controllerPackageName = "com.google.android.projection.gearhead",
                appPackageName = appPkg,
            ),
        )
    }

    @Test
    fun `availablePlayerCommandsFor removes only seek in current item and preserves trust boundary`() {
        val trustedDisabled = availablePlayerCommandsFor(isTrusted = true, disableScrubbing = true)
        assertFalse(trustedDisabled.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        assertTrue(trustedDisabled.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(trustedDisabled.contains(Player.COMMAND_GET_CURRENT_MEDIA_ITEM))
        assertTrue(trustedDisabled.contains(Player.COMMAND_GET_TIMELINE))
        assertTrue(trustedDisabled.contains(Player.COMMAND_SEEK_BACK))
        assertTrue(trustedDisabled.contains(Player.COMMAND_SEEK_FORWARD))

        val trustedEnabled = availablePlayerCommandsFor(isTrusted = true, disableScrubbing = false)
        assertEquals(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS, trustedEnabled)
        assertTrue(trustedEnabled.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))

        val untrustedDisabled =
            availablePlayerCommandsFor(isTrusted = false, disableScrubbing = true)
        assertFalse(untrustedDisabled.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        assertFalse(untrustedDisabled.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(untrustedDisabled.contains(Player.COMMAND_GET_CURRENT_MEDIA_ITEM))

        val untrustedEnabled =
            availablePlayerCommandsFor(isTrusted = false, disableScrubbing = false)
        assertEquals(
            MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_PLAYER_COMMANDS,
            untrustedEnabled,
        )
    }

    @Test
    fun `mediaSession disables platform ACTION_SEEK_TO and toggles dynamically while keeping in-app seek`() {
        val player = RecordingSeekPlayer(Looper.getMainLooper())
        var disableScrubbing = true
        val sessionCommands =
            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(AudioService.COMMAND_REWIND, Bundle.EMPTY))
                .add(SessionCommand(AudioService.COMMAND_FORWARD, Bundle.EMPTY))
                .build()
        val customLayout =
            listOf(
                CommandButton.Builder(CommandButton.ICON_SKIP_BACK_30)
                    .setSessionCommand(SessionCommand(AudioService.COMMAND_REWIND, Bundle.EMPTY))
                    .setDisplayName("Rewind")
                    .setEnabled(true)
                    .build(),
                CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
                    .setSessionCommand(SessionCommand(AudioService.COMMAND_FORWARD, Bundle.EMPTY))
                    .setDisplayName("Forward")
                    .setEnabled(true)
                    .build(),
            )

        val callback =
            object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                        .setAvailableSessionCommands(sessionCommands)
                        .setAvailablePlayerCommands(
                            playerCommandsForController(
                                session = session,
                                controller = controller,
                                appPackageName = context.packageName,
                                disableScrubbing = disableScrubbing,
                            ),
                        )
                        .setCustomLayout(customLayout)
                        .build()
            }

        val session =
            MediaSession.Builder(context, player)
                .setId("test_scrub_policy")
                .setCallback(callback)
                .build()
        mediaSession = session

        val notificationHints =
            Bundle().apply { putBoolean("androidx.media3.session.MediaNotificationManager", true) }
        val notificationFuture =
            MediaController.Builder(context, session.token)
                .setConnectionHints(notificationHints)
                .buildAsync()
        controllerFutures += notificationFuture

        val inAppFuture =
            MediaController.Builder(context, session.token)
                .setConnectionHints(Bundle.EMPTY)
                .buildAsync()
        controllerFutures += inAppFuture

        idleMainLooper()
        val notificationController = notificationFuture.get()
        val inAppController = inAppFuture.get()
        val (_, sessionCompat) = legacySessionCompatOf(session)

        assertFalse(
            notificationController.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
        )
        assertTrue(inAppController.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))

        val initialPlaybackState = sessionCompat.controller.playbackState
        assertNotNull(initialPlaybackState)
        assertEquals(0L, initialPlaybackState!!.actions and PlaybackStateCompat.ACTION_SEEK_TO)
        assertTrue(
            initialPlaybackState.customActions
                .map { it.action }
                .containsAll(
                    listOf(AudioService.COMMAND_REWIND, AudioService.COMMAND_FORWARD),
                ),
        )

        // Notification controller and SystemUI legacy seek cannot seek; in-app controller can still
        // seek
        notificationController.seekTo(120_000L)
        dispatchLegacySeekAsSystemUi(session, 120_000L)
        idleMainLooper()
        assertTrue(player.seekPositionsMs.isEmpty())

        inAppController.seekTo(120_000L)
        idleMainLooper()
        assertEquals(listOf(120_000L), player.seekPositionsMs)

        // Switch to regular music: platform scrubbing becomes enabled
        disableScrubbing = false
        updateSessionScrubCommands(session, context.packageName, sessionCommands, false)
        idleMainLooper()

        assertTrue(
            notificationController.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
        )
        val musicPlaybackState = sessionCompat.controller.playbackState
        assertNotNull(musicPlaybackState)
        assertTrue((musicPlaybackState!!.actions and PlaybackStateCompat.ACTION_SEEK_TO) != 0L)

        dispatchLegacySeekAsSystemUi(session, 240_000L)
        idleMainLooper()
        assertEquals(listOf(120_000L, 240_000L), player.seekPositionsMs)

        // Switch back to Jellyfin podcast / audiobook: platform scrubbing disabled again
        disableScrubbing = true
        updateSessionScrubCommands(session, context.packageName, sessionCommands, true)
        idleMainLooper()

        assertFalse(
            notificationController.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
        )
        assertTrue(inAppController.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        val podcastPlaybackState = sessionCompat.controller.playbackState
        assertNotNull(podcastPlaybackState)
        assertEquals(0L, podcastPlaybackState!!.actions and PlaybackStateCompat.ACTION_SEEK_TO)

        dispatchLegacySeekAsSystemUi(session, 360_000L)
        idleMainLooper()
        assertEquals(listOf(120_000L, 240_000L), player.seekPositionsMs)
    }

    private fun idleMainLooper() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun dispatchLegacySeekAsSystemUi(session: MediaSession, positionMs: Long) {
        val (legacyStub, _) = legacySessionCompatOf(session)
        val taskInterface =
            Class.forName("androidx.media3.session.MediaSessionLegacyStub\$SessionTask")
        val task =
            Proxy.newProxyInstance(taskInterface.classLoader, arrayOf(taskInterface)) { _, _, _ ->
                session.player.seekTo(positionMs)
                null
            }
        val dispatch =
            legacyStub.javaClass
                .getDeclaredMethod(
                    "dispatchSessionTaskWithPlayerCommand",
                    Int::class.javaPrimitiveType,
                    taskInterface,
                    LegacyMediaSessionManager.RemoteUserInfo::class.java,
                    Boolean::class.javaPrimitiveType,
                )
                .apply { isAccessible = true }
        dispatch.invoke(
            legacyStub,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            task,
            LegacyMediaSessionManager.RemoteUserInfo("com.android.systemui", 1000, 1000),
            true,
        )
    }

    private fun legacySessionCompatOf(
        session: MediaSession,
    ): Pair<MediaSessionCompat.Callback, MediaSessionCompat> {
        val getImpl =
            MediaSession::class.java.getDeclaredMethod("getImpl").apply { isAccessible = true }
        val impl = getImpl.invoke(session)
        val getLegacyStub =
            impl.javaClass.getDeclaredMethod("getMediaSessionLegacyStub").apply {
                isAccessible = true
            }
        val legacyStub = getLegacyStub.invoke(impl)
        val getSessionCompat =
            legacyStub.javaClass.getDeclaredMethod("getSessionCompat").apply {
                isAccessible = true
            }
        return (legacyStub as MediaSessionCompat.Callback) to
            (getSessionCompat.invoke(legacyStub) as MediaSessionCompat)
    }

    private class RecordingSeekPlayer(looper: Looper) : SimpleBasePlayer(looper) {
        val seekPositionsMs = mutableListOf<Long>()

        private val itemData =
            MediaItemData.Builder("book-1")
                .setMediaItem(MediaItem.fromUri("https://example.com/book.mp3"))
                .setIsSeekable(true)
                .setDurationUs(3_600_000_000L)
                .build()

        override fun getState(): State =
            State.Builder()
                .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
                .setPlayWhenReady(true, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(STATE_READY)
                .setPlaylist(listOf(itemData))
                .build()

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int,
        ): ListenableFuture<*> {
            seekPositionsMs += positionMs
            return Futures.immediateVoidFuture()
        }
    }
}
