package com.makd.afinity.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import timber.log.Timber

internal fun Activity.safeSetPictureInPictureParams(params: PictureInPictureParams): Boolean {
    return try {
        setPictureInPictureParams(params)
        true
    } catch (e: IllegalStateException) {
        Timber.w(e, "Picture-in-Picture is not supported in current activity state")
        false
    } catch (e: IllegalArgumentException) {
        Timber.w(e, "Invalid Picture-in-Picture params")
        false
    }
}

internal fun Activity.safeEnterPictureInPictureMode(params: PictureInPictureParams): Boolean {
    return try {
        enterPictureInPictureMode(params)
    } catch (e: IllegalStateException) {
        Timber.w(e, "Failed to enter PiP mode: activity does not support PiP")
        false
    } catch (e: IllegalArgumentException) {
        Timber.e(e, "Failed to enter PiP mode")
        false
    }
}
