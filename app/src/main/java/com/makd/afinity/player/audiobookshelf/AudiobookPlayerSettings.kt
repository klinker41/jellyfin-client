package com.makd.afinity.player.audiobookshelf

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.makd.afinity.data.models.player.SeekStep
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class AudiobookPlayerSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = preferences(context)

    private val _seekBack = MutableStateFlow(readStep(prefs, KEY_SEEK_BACK))
    val seekBack: StateFlow<SeekStep> = _seekBack.asStateFlow()

    private val _seekForward = MutableStateFlow(readStep(prefs, KEY_SEEK_FORWARD))
    val seekForward: StateFlow<SeekStep> = _seekForward.asStateFlow()

    private val _smartRewind = MutableStateFlow(prefs.getBoolean(KEY_SMART_REWIND, true))
    val smartRewind: StateFlow<Boolean> = _smartRewind.asStateFlow()

    private val _shakeToExtend = MutableStateFlow(prefs.getBoolean(KEY_SHAKE, true))
    val shakeToExtend: StateFlow<Boolean> = _shakeToExtend.asStateFlow()

    fun setSeekBack(step: SeekStep) {
        _seekBack.value = step
        prefs.edit { putInt(KEY_SEEK_BACK, step.seconds) }
    }

    fun setSeekForward(step: SeekStep) {
        _seekForward.value = step
        prefs.edit { putInt(KEY_SEEK_FORWARD, step.seconds) }
    }

    fun setSmartRewind(enabled: Boolean) {
        _smartRewind.value = enabled
        prefs.edit { putBoolean(KEY_SMART_REWIND, enabled) }
    }

    fun setShakeToExtend(enabled: Boolean) {
        _shakeToExtend.value = enabled
        prefs.edit { putBoolean(KEY_SHAKE, enabled) }
    }

    companion object {
        private const val PREFS_NAME = "audiobook_player_settings"
        private const val KEY_SEEK_BACK = "seek_back_seconds"
        private const val KEY_SEEK_FORWARD = "seek_forward_seconds"
        private const val KEY_SMART_REWIND = "smart_rewind"
        private const val KEY_SHAKE = "shake_to_extend"

        val DEFAULT_SEEK_STEP = SeekStep.THIRTY

        fun seekSteps(context: Context): Pair<SeekStep, SeekStep> {
            val prefs = preferences(context)
            return readStep(prefs, KEY_SEEK_BACK) to readStep(prefs, KEY_SEEK_FORWARD)
        }

        private fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private fun readStep(prefs: SharedPreferences, key: String): SeekStep =
            SeekStep.fromSeconds(prefs.getInt(key, DEFAULT_SEEK_STEP.seconds), DEFAULT_SEEK_STEP)
    }
}
