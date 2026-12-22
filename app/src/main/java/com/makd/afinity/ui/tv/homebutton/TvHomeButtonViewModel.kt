package com.makd.afinity.ui.tv.homebutton

import androidx.lifecycle.ViewModel
import com.makd.afinity.homebutton.HomeButtonManager
import com.makd.afinity.homebutton.HomeButtonState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class TvHomeButtonViewModel @Inject constructor(private val manager: HomeButtonManager) :
    ViewModel() {

    val state: StateFlow<HomeButtonState> = manager.state

    val setHomeCommand: String by lazy { manager.setHomeCommand() }

    fun prepareReplacement() = manager.prepareReplacement()

    fun endReplacement() = manager.endReplacement()

    fun checkTvSettings() = manager.checkHomeScreen()
}
