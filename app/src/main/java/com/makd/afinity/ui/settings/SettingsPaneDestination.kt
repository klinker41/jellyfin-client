package com.makd.afinity.ui.settings

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

sealed interface SettingsPaneDestination : Parcelable {
    @Parcelize data object Player : SettingsPaneDestination

    @Parcelize data object Downloads : SettingsPaneDestination

    @Parcelize data object StorageSettings : SettingsPaneDestination

    @Parcelize data object ServerManagement : SettingsPaneDestination

    @Parcelize data object SessionSwitcher : SettingsPaneDestination

    @Parcelize data object QuickConnect : SettingsPaneDestination

    companion object {
        const val PAGE_DOWNLOADS = "downloads"
        const val PAGE_SERVER_MANAGEMENT = "server_management"

        fun fromPageKey(key: String?): SettingsPaneDestination? =
            when (key) {
                PAGE_DOWNLOADS -> Downloads
                PAGE_SERVER_MANAGEMENT -> ServerManagement
                else -> null
            }
    }
}
