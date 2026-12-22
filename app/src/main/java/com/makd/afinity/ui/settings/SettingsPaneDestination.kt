package com.makd.afinity.ui.settings

import kotlinx.serialization.Serializable

@Serializable
sealed interface SettingsPaneDestination {
    @Serializable data object Player : SettingsPaneDestination

    @Serializable data object Downloads : SettingsPaneDestination

    @Serializable data object StorageSettings : SettingsPaneDestination

    @Serializable data object ServerManagement : SettingsPaneDestination

    @Serializable data object SessionSwitcher : SettingsPaneDestination

    @Serializable data object QuickConnect : SettingsPaneDestination

    @Serializable data object HomeButton : SettingsPaneDestination
}
