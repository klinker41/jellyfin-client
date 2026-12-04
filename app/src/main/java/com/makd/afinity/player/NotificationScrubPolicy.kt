package com.makd.afinity.player

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommands

@OptIn(UnstableApi::class)
internal fun shouldDisableNotificationScrubbing(
    activeEngine: AudioService.ActiveEngine,
    isPlayingJellyfinPodcast: Boolean,
): Boolean =
    activeEngine == AudioService.ActiveEngine.ABS ||
        (activeEngine == AudioService.ActiveEngine.MUSIC && isPlayingJellyfinPodcast)

internal fun shouldRestrictControllerScrubbing(
    isMediaNotificationController: Boolean,
    controllerPackageName: String,
    appPackageName: String,
): Boolean = isMediaNotificationController || controllerPackageName != appPackageName

@OptIn(UnstableApi::class)
internal fun availablePlayerCommandsFor(
    isTrusted: Boolean,
    disableScrubbing: Boolean,
): Player.Commands {
    val base =
        if (isTrusted) MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
        else MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_PLAYER_COMMANDS
    return if (disableScrubbing) {
        base.buildUpon().remove(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM).build()
    } else {
        base
    }
}

@OptIn(UnstableApi::class)
internal fun playerCommandsForController(
    session: MediaSession,
    controller: MediaSession.ControllerInfo,
    appPackageName: String,
    disableScrubbing: Boolean,
): Player.Commands {
    val restrict =
        shouldRestrictControllerScrubbing(
            isMediaNotificationController = session.isMediaNotificationController(controller),
            controllerPackageName = controller.packageName,
            appPackageName = appPackageName,
        )
    return availablePlayerCommandsFor(
        isTrusted = controller.isTrusted,
        disableScrubbing = disableScrubbing && restrict,
    )
}

@OptIn(UnstableApi::class)
internal fun updateSessionScrubCommands(
    session: MediaSession,
    appPackageName: String,
    sessionCommands: SessionCommands,
    disableScrubbing: Boolean,
) {
    val notificationController = session.mediaNotificationControllerInfo
    if (notificationController != null) {
        session.setAvailableCommands(
            notificationController,
            sessionCommands,
            availablePlayerCommandsFor(
                isTrusted = notificationController.isTrusted,
                disableScrubbing = disableScrubbing,
            ),
        )
    }
    for (controller in session.connectedControllers) {
        if (controller == notificationController) continue
        if (
            shouldRestrictControllerScrubbing(
                isMediaNotificationController = session.isMediaNotificationController(controller),
                controllerPackageName = controller.packageName,
                appPackageName = appPackageName,
            )
        ) {
            session.setAvailableCommands(
                controller,
                sessionCommands,
                availablePlayerCommandsFor(
                    isTrusted = controller.isTrusted,
                    disableScrubbing = disableScrubbing,
                ),
            )
        }
    }
}
