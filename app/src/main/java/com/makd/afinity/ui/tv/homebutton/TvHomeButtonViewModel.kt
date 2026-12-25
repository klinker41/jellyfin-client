package com.makd.afinity.ui.tv.homebutton

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.homebutton.HomeButtonManager
import com.makd.afinity.homebutton.HomeButtonState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class TvHomeButtonViewModel
@Inject
constructor(
    private val manager: HomeButtonManager,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    val state: StateFlow<HomeButtonState> = manager.state

    val backStartsScreensaver: StateFlow<Boolean?> =
        preferencesRepository
            .getBackStartsScreensaverFlow()
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val setHomeCommand: String by lazy { manager.setHomeCommand() }

    fun prepareReplacement() = manager.prepareReplacement()

    fun endReplacement() = manager.endReplacement()

    fun checkTvSettings() = manager.checkHomeScreen()

    fun setBackStartsScreensaver(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBackStartsScreensaver(enabled) }
    }

    fun startScreensaver() = manager.startScreensaver()
}
