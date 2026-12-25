package com.makd.afinity.ui.tv.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.NavKey
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.ui.components.LocalTvTopTabs
import com.makd.afinity.ui.components.TvTopTab
import com.makd.afinity.ui.components.TvTopTabs
import com.makd.afinity.ui.tv.apps.LocalIsTvHomeScreen
import com.makd.afinity.ui.tv.homebutton.TvHomeBackHandler
import com.makd.afinity.ui.tv.homebutton.TvHomeButtonViewModel

@Composable
fun TvNavigationFrame(
    tabs: List<TvTopTab>,
    selectedKey: NavKey,
    onTabClick: (TvTopTab) -> Boolean,
    onAddAccount: (Server) -> Unit,
    accountKey: String?,
    isHomeShown: () -> Boolean,
    modifier: Modifier = Modifier,
    homeButtonViewModel: TvHomeButtonViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val homeButton by homeButtonViewModel.state.collectAsStateWithLifecycle()
    val backStartsScreensaver by
        homeButtonViewModel.backStartsScreensaver.collectAsStateWithLifecycle()
    TvHomeBackHandler(
        enabled = homeButton.opensAfinity,
        startsScreensaver = backStartsScreensaver == true,
        isHomeShown = isHomeShown,
        onStartScreensaver = { homeButtonViewModel.startScreensaver() },
    )

    val tabFocusPending = rememberSaveable(accountKey) { mutableStateOf(true) }
    val tvTopTabs =
        remember(tabs, selectedKey, onTabClick, tabFocusPending) {
            TvTopTabs(
                tabs = tabs,
                selected = tabs.find { it.key == selectedKey },
                pendingFocus = tabFocusPending,
                onNavigate = onTabClick,
            )
        }

    val viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val profileMenuHost =
        remember(viewModelStoreOwner, onAddAccount) {
            TvProfileMenuHost(
                viewModelStoreOwner = viewModelStoreOwner,
                onAddAccount = onAddAccount,
            )
        }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        CompositionLocalProvider(
            LocalTvTopTabs provides tvTopTabs,
            LocalIsTvHomeScreen provides homeButton.isHomeScreen,
            LocalTvProfileMenuHost provides profileMenuHost,
            content = content,
        )
    }
}
