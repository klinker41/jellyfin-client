package com.makd.afinity.homebutton

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Immutable
import com.makd.afinity.util.tryToStart
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class HomeButtonState(val replacement: HomeReplacement = HomeReplacement()) {
    val opensAfinity: Boolean
        get() = replacement.isRealHome

    val isHomeScreen: Boolean
        get() = replacement.isRealHome
}

@Singleton
class HomeButtonManager
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state =
        MutableStateFlow(HomeButtonState(replacement = findHomeReplacement(context)))
    val state: StateFlow<HomeButtonState> = _state.asStateFlow()

    fun prepareOnTv() = checkHomeScreen()

    fun checkHomeScreen() {
        scope.launch {
            val replacement = withContext(Dispatchers.Default) { findHomeReplacement(context) }
            _state.update { it.copy(replacement = replacement) }
        }
    }

    fun prepareReplacement() = setReplacement(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)

    fun endReplacement(): Boolean {
        if (!findHomeReplacement(context).hasOtherHome) {
            checkHomeScreen()
            return false
        }
        setReplacement(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        return true
    }

    private fun setReplacement(enabledState: Int) {
        context.packageManager.setComponentEnabledSetting(
            homeScreenComponent(context),
            enabledState,
            PackageManager.DONT_KILL_APP,
        )
        checkHomeScreen()
    }

    fun setHomeCommand(): String =
        "adb shell cmd package set-home-activity --user 0 " +
            homeScreenComponent(context).flattenToString()

    fun startScreensaver(): Boolean =
        context.tryToStart(Intent(SCREENSAVER_ACTION)) ||
            context.tryToStart(
                Intent(Intent.ACTION_MAIN).setClassName(SYSTEM_UI_PACKAGE, SYSTEM_UI_SCREENSAVER),
            )

    companion object {
        const val EXTRA_HOME_PRESSED = "com.makd.afinity.HOME_PRESSED"
        private const val SCREENSAVER_ACTION = "com.google.android.pano.action.SLEEP"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val SYSTEM_UI_SCREENSAVER = "com.android.systemui.Somnambulator"
    }
}
