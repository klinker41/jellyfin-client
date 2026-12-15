package com.makd.afinity.ui.settings

import android.os.Bundle
import android.os.Parcelable
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.MutableThreePaneScaffoldState
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.hilt.lifecycle.viewmodel.compose.rememberHiltViewModelFactory
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makd.afinity.R
import com.makd.afinity.core.AppConstants
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.UnreachableReason
import com.makd.afinity.data.models.server.ConnectionType
import com.makd.afinity.navigation.LocalPlayerOffset
import com.makd.afinity.tvlauncher.ui.TvLauncherSettingsSection
import com.makd.afinity.ui.components.AfinityBackButton
import com.makd.afinity.ui.components.AfinityDialogTitle
import com.makd.afinity.ui.components.AfinityScreen
import com.makd.afinity.ui.components.AfinityTopAppBarTitle
import com.makd.afinity.ui.components.AfinityTopBar
import com.makd.afinity.ui.components.AsyncImage
import com.makd.afinity.ui.components.ConnectionIndicatorBadge
import com.makd.afinity.ui.components.PaneSubPage
import com.makd.afinity.ui.components.PaneSubPageHost
import com.makd.afinity.ui.components.SettingsDivider
import com.makd.afinity.ui.components.SettingsGroup
import com.makd.afinity.ui.components.SettingsItem
import com.makd.afinity.ui.components.SettingsSwitchItem
import com.makd.afinity.ui.components.afinityDialogProperties
import com.makd.afinity.ui.components.connectionIndicatorColor
import com.makd.afinity.ui.components.connectionLabel
import com.makd.afinity.ui.components.listDetailPaneDirective
import com.makd.afinity.ui.rewind.year.YourYearEntryViewModel
import com.makd.afinity.ui.settings.downloads.DownloadSettingsScreen
import com.makd.afinity.ui.settings.downloads.StorageSettingsScreen
import com.makd.afinity.ui.settings.player.PlayerOptionsScreen
import com.makd.afinity.ui.settings.servers.AddEditServerScreen
import com.makd.afinity.ui.settings.servers.AddEditServerViewModel
import com.makd.afinity.ui.settings.servers.ServerManagementScreen
import com.makd.afinity.ui.settings.servers.ServerManagementViewModel
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import timber.log.Timber

internal val SettingsPaneContentMaxWidth = 560.dp

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private val SettingsBackBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange
private const val SETTINGS_PANE_FADE_MILLIS = 700
private val SettingsPaneEnter = fadeIn(animationSpec = tween(SETTINGS_PANE_FADE_MILLIS))
private val SettingsPaneExit = fadeOut(animationSpec = tween(SETTINGS_PANE_FADE_MILLIS))

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onAddAccountClick: (serverUrl: String) -> Unit,
    modifier: Modifier = Modifier,
    initialPane: SettingsPaneDestination? = null,
    onServerManagementShownChange: (Boolean) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    onOpenYourYear: (Int) -> Unit = {},
    yearEntryViewModel: YourYearEntryViewModel = hiltViewModel(),
) {
    val yourYearMenuYear by yearEntryViewModel.menuYear.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val effectiveOfflineMode by viewModel.effectiveOfflineMode.collectAsStateWithLifecycle()
    val connectionType by viewModel.connectionType.collectAsStateWithLifecycle()
    val manualOfflineMode by viewModel.manualOfflineMode.collectAsStateWithLifecycle()
    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsStateWithLifecycle()
    val connectivity by viewModel.connectivity.collectAsStateWithLifecycle()
    val unreachableReason = (connectivity as? Connectivity.ServerUnreachable)?.reason
    val hasOfflineMedia by viewModel.hasOfflineMedia.collectAsStateWithLifecycle()

    val isTelevision = LocalIsTelevision.current

    var showLogoutDialog by remember { mutableStateOf(false) }
    val playerOffset = LocalPlayerOffset.current
    val customDirective = listDetailPaneDirective()
    val isDualPane = customDirective.maxHorizontalPartitions >= 2

    var activeRole by rememberSaveable { mutableStateOf(ListDetailPaneScaffoldRole.List) }
    var activePane by rememberSaveable { mutableStateOf(initialPane) }

    val navigator =
        key(isDualPane) {
            val initialHistory =
                if (isDualPane) {
                    listOf(
                        ThreePaneScaffoldDestinationItem(
                            ListDetailPaneScaffoldRole.Detail,
                            activePane ?: SettingsPaneDestination.Player,
                        ),
                    )
                } else {
                    listOfNotNull(
                        ThreePaneScaffoldDestinationItem<SettingsPaneDestination>(
                            ListDetailPaneScaffoldRole.List,
                            null,
                        ),
                        activePane?.let {
                            ThreePaneScaffoldDestinationItem(ListDetailPaneScaffoldRole.Detail, it)
                        },
                    )
                }

            rememberListDetailPaneScaffoldNavigator(
                scaffoldDirective = customDirective,
                initialDestinationHistory = initialHistory,
            )
        }

    LaunchedEffect(navigator.currentDestination) {
        navigator.currentDestination?.let { dest ->
            activeRole = dest.pane
            activePane = dest.contentKey
        }
    }

    val showingServerManagement =
        navigator.currentDestination?.contentKey == SettingsPaneDestination.ServerManagement
    LaunchedEffect(showingServerManagement) {
        onServerManagementShownChange(showingServerManagement)
    }
    DisposableEffect(Unit) { onDispose { onServerManagementShownChange(false) } }

    val scope = rememberCoroutineScope()

    fun openSection(section: SettingsPaneDestination) {
        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, section) }
    }

    val listEndPadding = if (isDualPane) 0.dp else 16.dp
    val logoutEndPadding = if (isDualPane) 8.dp else 24.dp

    if (showLogoutDialog) {
        LogoutConfirmationDialog(
            onConfirm = {
                showLogoutDialog = false
                viewModel.logout()
            },
            onDismiss = { showLogoutDialog = false },
        )
    }

    uiState.error?.let { error ->
        LaunchedEffect(error) { Timber.e("Settings error: $error") }
        AlertDialog(
            properties = afinityDialogProperties(),
            onDismissRequest = { viewModel.clearError() },
            title = { AfinityDialogTitle(text = stringResource(R.string.dialog_error_title)) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError() }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    val scaffoldState =
        remember(navigator) { MutableThreePaneScaffoldState(navigator.scaffoldValue) }
    LaunchedEffect(scaffoldState, navigator.scaffoldValue) {
        scaffoldState.animateTo(navigator.scaffoldValue)
    }

    PredictiveBackHandler(enabled = navigator.canNavigateBack(SettingsBackBehavior)) { events ->
        val previousValue = navigator.peekPreviousScaffoldValue(SettingsBackBehavior)
        try {
            events.collect { event -> scaffoldState.seekTo(event.progress, previousValue, false) }
            navigator.navigateBack(SettingsBackBehavior)
        } catch (_: CancellationException) {
            withContext(NonCancellable) { scaffoldState.animateTo(navigator.scaffoldValue) }
        }
    }

    ListDetailPaneScaffold(
        directive = navigator.scaffoldDirective,
        scaffoldState = scaffoldState,
        modifier = modifier,
        listPane = {
            AnimatedPane(
                modifier = Modifier.preferredWidth(customDirective.defaultPanePreferredWidth),
                enterTransition = SettingsPaneEnter,
                exitTransition = SettingsPaneExit,
            ) {
                AfinityScreen(
                    topBar = { backgroundOpacity ->
                        AfinityTopBar(
                            title = {
                                AfinityTopAppBarTitle(stringResource(R.string.settings_title))
                            },
                            navigationIcon = { AfinityBackButton(onClick = onBackClick) },
                            backgroundOpacity = backgroundOpacity,
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                ) { innerPadding ->
                    val layoutDirection = LocalLayoutDirection.current
                    val customPadding =
                        PaddingValues(
                            top = innerPadding.calculateTopPadding(),
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                            bottom = max(innerPadding.calculateBottomPadding(), playerOffset),
                        )
                    if (uiState.isLoading) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(customPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding =
                                PaddingValues(
                                    top = customPadding.calculateTopPadding() + 16.dp,
                                    start = customPadding.calculateStartPadding(layoutDirection),
                                    end = customPadding.calculateEndPadding(layoutDirection),
                                    bottom = customPadding.calculateBottomPadding() + 16.dp,
                                ),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            item(key = "profile") {
                                ProfileHeader(
                                    userName =
                                        uiState.currentUser?.name
                                            ?: stringResource(R.string.unknown_user),
                                    serverName = uiState.serverName,
                                    serverUrl = uiState.serverUrl,
                                    serverVersion = uiState.serverVersion,
                                    userProfileImageUrl = uiState.userProfileImageUrl,
                                    connectionType = connectionType,
                                    modifier =
                                        Modifier.padding(
                                            start = 16.dp,
                                            end = listEndPadding,
                                            top = 8.dp,
                                            bottom = 8.dp,
                                        ),
                                )
                            }

                            if (isTelevision) {
                                item(key = "tv_launcher") {
                                    TvLauncherSettingsSection(endPadding = listEndPadding)
                                }
                            }

                            yourYearMenuYear?.let { year ->
                                item(key = "your_year") {
                                    SettingsGroup(endPadding = listEndPadding) {
                                        SettingsItem(
                                            icon =
                                                painterResource(id = R.drawable.ic_tabler_history),
                                            title = stringResource(R.string.rewind_title_fmt, year),
                                            subtitle = uiState.serverName,
                                            onClick = { onOpenYourYear(year) },
                                        )
                                    }
                                }
                            }

                            item {
                                SettingsGroup(
                                    title = stringResource(R.string.pref_group_general),
                                    endPadding = listEndPadding,
                                ) {
                                    SettingsSwitchItem(
                                        icon = painterResource(id = R.drawable.ic_cloud_off),
                                        title = stringResource(R.string.pref_offline_mode),
                                        subtitle =
                                            if (!isNetworkAvailable)
                                                stringResource(R.string.offline_mode_no_connection)
                                            else if (manualOfflineMode)
                                                stringResource(R.string.offline_mode_manual)
                                            else if (unreachableReason != null)
                                                stringResource(
                                                    if (
                                                        unreachableReason ==
                                                            UnreachableReason.NO_ROUTE
                                                    )
                                                        R.string.offline_mode_no_route
                                                    else R.string.offline_mode_unreachable,
                                                )
                                            else stringResource(R.string.offline_mode_force),
                                        checked = effectiveOfflineMode,
                                        onCheckedChange = viewModel::toggleOfflineMode,
                                        enabled = isNetworkAvailable,
                                    )
                                }
                            }

                            item {
                                SettingsGroup(
                                    title = stringResource(R.string.pref_group_playback_downloads),
                                    endPadding = listEndPadding,
                                ) {
                                    SettingsItem(
                                        icon =
                                            painterResource(id = R.drawable.ic_playback_settings),
                                        title = stringResource(R.string.pref_playback),
                                        subtitle = stringResource(R.string.pref_playback_summary),
                                        onClick = { openSection(SettingsPaneDestination.Player) },
                                    )
                                    SettingsDivider()
                                    SettingsItem(
                                        icon = painterResource(id = R.drawable.ic_database),
                                        title = stringResource(R.string.pref_downloads_and_storage),
                                        subtitle =
                                            stringResource(
                                                R.string.pref_downloads_and_storage_summary,
                                            ),
                                        onClick = {
                                            openSection(SettingsPaneDestination.StorageSettings)
                                        },
                                    )
                                    if (hasOfflineMedia) {
                                        SettingsDivider()
                                        SettingsItem(
                                            icon = painterResource(id = R.drawable.ic_download),
                                            title = stringResource(R.string.pref_offline_media),
                                            subtitle =
                                                stringResource(R.string.pref_offline_media_summary),
                                            onClick = {
                                                openSection(SettingsPaneDestination.Downloads)
                                            },
                                        )
                                    }
                                }
                            }

                            item {
                                SettingsGroup(
                                    title = stringResource(R.string.pref_group_account),
                                    endPadding = listEndPadding,
                                ) {
                                    SettingsItem(
                                        icon = painterResource(id = R.drawable.ic_user),
                                        title = stringResource(R.string.pref_switch_session),
                                        subtitle =
                                            stringResource(R.string.pref_switch_session_summary),
                                        onClick =
                                            if (!effectiveOfflineMode) {
                                                {
                                                    openSection(
                                                        SettingsPaneDestination.SessionSwitcher,
                                                    )
                                                }
                                            } else null,
                                    )
                                    SettingsDivider()
                                    SettingsItem(
                                        icon = painterResource(id = R.drawable.ic_server),
                                        title = stringResource(R.string.pref_manage_servers),
                                        subtitle =
                                            stringResource(R.string.pref_manage_servers_summary),
                                        onClick = {
                                            openSection(SettingsPaneDestination.ServerManagement)
                                        },
                                    )
                                    SettingsDivider()
                                    SettingsItem(
                                        icon = painterResource(id = R.drawable.ic_quickconnect),
                                        title =
                                            stringResource(R.string.pref_authorize_quickconnect),
                                        subtitle =
                                            stringResource(
                                                R.string.pref_authorize_quickconnect_summary,
                                            ),
                                        onClick =
                                            if (!effectiveOfflineMode) {
                                                {
                                                    openSection(
                                                        SettingsPaneDestination.QuickConnect,
                                                    )
                                                }
                                            } else null,
                                    )
                                }
                            }

                            item {
                                SettingsGroup(
                                    title = stringResource(R.string.pref_group_about),
                                    endPadding = listEndPadding,
                                ) {
                                    val buildType =
                                        when {
                                            AppConstants.IS_DEBUG ->
                                                stringResource(R.string.build_debug)
                                            AppConstants.IS_NIGHTLY ->
                                                stringResource(R.string.build_nightly)
                                            else -> stringResource(R.string.build_release)
                                        }
                                    SettingsItem(
                                        icon = painterResource(id = R.drawable.ic_source_code),
                                        title = stringResource(R.string.pref_about_app),
                                        subtitle =
                                            stringResource(
                                                R.string.version_fmt,
                                                AppConstants.VERSION_NAME,
                                                buildType,
                                            ),
                                        onClick = null,
                                    )
                                }
                            }

                            item {
                                Box(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .padding(start = 24.dp, end = logoutEndPadding)
                                            .padding(bottom = 32.dp),
                                ) {
                                    Button(
                                        onClick = { showLogoutDialog = true },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                        colors =
                                            ButtonDefaults.buttonColors(
                                                containerColor =
                                                    MaterialTheme.colorScheme.errorContainer,
                                                contentColor =
                                                    MaterialTheme.colorScheme.onErrorContainer,
                                            ),
                                        shape = RoundedCornerShape(16.dp),
                                        enabled = !uiState.isLoggingOut,
                                    ) {
                                        if (uiState.isLoggingOut) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            Icon(
                                                painter =
                                                    painterResource(id = R.drawable.ic_logout),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.action_logout),
                                                style =
                                                    MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        detailPane = {
            AnimatedPane(
                modifier =
                    Modifier.windowInsetsPadding(
                        WindowInsets.systemBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                    ),
                enterTransition = SettingsPaneEnter,
                exitTransition = SettingsPaneExit,
            ) {
                PaneSubPageHost {
                    when (navigator.currentDestination?.contentKey) {
                        is SettingsPaneDestination.Player ->
                            PlayerOptionsScreen(
                                showBackButton = !isDualPane,
                                onBackClick = {
                                    scope.launch {
                                        navigator.navigateBack(SettingsBackBehavior)
                                    }
                                },
                            )
                        is SettingsPaneDestination.Downloads ->
                            DownloadSettingsScreen(
                                showBackButton = !isDualPane,
                                onBackClick = {
                                    scope.launch {
                                        navigator.navigateBack(SettingsBackBehavior)
                                    }
                                },
                            )
                        is SettingsPaneDestination.StorageSettings ->
                            StorageSettingsScreen(
                                showBackButton = !isDualPane,
                                onBackClick = {
                                    scope.launch {
                                        navigator.navigateBack(SettingsBackBehavior)
                                    }
                                },
                            )
                        is SettingsPaneDestination.ServerManagement -> {
                            val serverManagementViewModel: ServerManagementViewModel =
                                hiltViewModel()
                            var addEditRequest by rememberSaveable {
                                mutableStateOf<AddEditServerRequest?>(null)
                            }
                            ServerManagementScreen(
                                onBackClick = {
                                    scope.launch {
                                        navigator.navigateBack(SettingsBackBehavior)
                                    }
                                },
                                onAddServerClick = {
                                    addEditRequest =
                                        AddEditServerRequest(
                                            serverId = null,
                                            openedAt = System.currentTimeMillis(),
                                        )
                                },
                                onEditServerClick = { serverId ->
                                    addEditRequest =
                                        AddEditServerRequest(
                                            serverId = serverId,
                                            openedAt = System.currentTimeMillis(),
                                        )
                                },
                                isDualPane = isDualPane,
                                onLoginToServer = onAddAccountClick,
                                viewModel = serverManagementViewModel,
                            )
                            addEditRequest?.let { request ->
                                val close = {
                                    addEditRequest = null
                                    serverManagementViewModel.loadServers()
                                }
                                PaneSubPage(title = "", onDismiss = close, framed = false) {
                                    AddEditServerPane(request = request, onBackClick = close)
                                }
                            }
                        }
                        is SettingsPaneDestination.SessionSwitcher ->
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                SessionSwitcherContent(
                                    modifier =
                                        Modifier.widthIn(max = SettingsPaneContentMaxWidth)
                                            .fillMaxHeight(),
                                    onClose = {
                                        scope.launch {
                                            navigator.navigateBack(SettingsBackBehavior)
                                        }
                                    },
                                    onDismiss = {
                                        scope.launch {
                                            navigator.navigateBack(SettingsBackBehavior)
                                        }
                                    },
                                    onAddAccountClick = { server ->
                                        scope.launch {
                                            navigator.navigateBack(SettingsBackBehavior)
                                        }
                                        onAddAccountClick(server.address)
                                    },
                                )
                            }
                        is SettingsPaneDestination.QuickConnect ->
                            QuickConnectPane(
                                isAuthorizing = uiState.isAuthorizingQuickConnect,
                                isSuccess = uiState.quickConnectAuthSuccess,
                                errorMessage = uiState.quickConnectAuthError,
                                onAuthorize = { code -> viewModel.authorizeQuickConnect(code) },
                                showBackButton = !isDualPane,
                                onBackClick = {
                                    scope.launch {
                                        navigator.navigateBack(SettingsBackBehavior)
                                    }
                                    viewModel.clearQuickConnectAuthState()
                                },
                            )
                        null -> Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        },
    )
}

@Composable
fun ProfileHeader(
    modifier: Modifier = Modifier,
    userName: String,
    serverName: String?,
    serverUrl: String?,
    serverVersion: String? = null,
    userProfileImageUrl: String?,
    connectionType: ConnectionType,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(top = 24.dp, bottom = 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier.size(96.dp).graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (userProfileImageUrl != null) {
                    AsyncImage(
                        imageUrl = userProfileImageUrl,
                        contentDescription = stringResource(R.string.cd_profile_picture),
                        targetWidth = 96.dp,
                        targetHeight = 96.dp,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = userName.take(1).uppercase(),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ConnectionIndicatorBadge(
                connectionType = connectionType,
                modifier = Modifier.align(Alignment.BottomEnd),
                size = 28.dp,
                iconSize = 14.dp,
                ringPadding = 3.dp,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = userName,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 32.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_server),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = serverName ?: stringResource(R.string.unknown_server),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (serverVersion != null) {
                        VerticalDivider(modifier = Modifier.height(12.dp))
                        Text(
                            text = "v$serverVersion",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    VerticalDivider(modifier = Modifier.height(12.dp))
                    Text(
                        text = connectionLabel(connectionType),
                        style = MaterialTheme.typography.labelLarge,
                        color = connectionIndicatorColor(connectionType),
                    )
                }
            }
        }
    }
}

@Composable
private fun LogoutConfirmationDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        properties = afinityDialogProperties(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(id = R.drawable.ic_logout),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { AfinityDialogTitle(text = stringResource(R.string.dialog_logout_title)) },
        text = {
            Text(
                stringResource(R.string.dialog_logout_message),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
            ) {
                Text(stringResource(R.string.action_logout))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun QuickConnectPane(
    isAuthorizing: Boolean,
    isSuccess: Boolean,
    errorMessage: String?,
    onAuthorize: (String) -> Unit,
    showBackButton: Boolean,
    onBackClick: () -> Unit,
) {
    val codeState = rememberQuickConnectCode()
    val code = codeState.text.toString()

    LaunchedEffect(isSuccess) {
        if (isSuccess) kotlinx.coroutines.delay(1200.milliseconds)
        if (isSuccess) onBackClick()
    }

    AfinityScreen(
        topBar = { backgroundOpacity ->
            AfinityTopBar(
                title = {
                    AfinityTopAppBarTitle(stringResource(R.string.pref_authorize_quickconnect))
                },
                navigationIcon = { if (showBackButton) AfinityBackButton(onClick = onBackClick) },
                backgroundOpacity = backgroundOpacity,
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_security),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp).padding(top = 8.dp),
            )

            QuickConnectDigitEntry(
                codeState = codeState,
                isAuthorizing = isAuthorizing,
                isSuccess = isSuccess,
                errorMessage = errorMessage,
            )

            Button(
                onClick = { onAuthorize(code) },
                enabled = code.length == QuickConnectCodeLength && !isAuthorizing && !isSuccess,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isAuthorizing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.action_authorize))
                }
            }
        }
    }
}

@Parcelize
private data class AddEditServerRequest(val serverId: String?, val openedAt: Long) : Parcelable

@Composable
private fun AddEditServerPane(request: AddEditServerRequest, onBackClick: () -> Unit) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    val factory = rememberHiltViewModelFactory()
    val baseExtras =
        (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
            ?: CreationExtras.Empty
    val extras =
        remember(baseExtras, request) {
            MutableCreationExtras(baseExtras).apply {
                set(
                    DEFAULT_ARGS_KEY,
                    Bundle().apply { putString("serverId", request.serverId) },
                )
            }
        }
    val viewModel: AddEditServerViewModel =
        viewModel(
            viewModelStoreOwner = owner,
            key = "add_edit_server_${request.openedAt}",
            factory = factory,
            extras = extras,
        )
    AddEditServerScreen(onBackClick = onBackClick, viewModel = viewModel)
}
