package com.immortal521.colorosiconspatch.ui

import android.content.Context
import android.content.IntentFilter
import android.os.Parcelable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.immortal521.colorosiconspatch.R
import com.immortal521.colorosiconspatch.data.AppSettingsState
import com.immortal521.colorosiconspatch.data.IconIndexLoadResult
import com.immortal521.colorosiconspatch.data.IconSyncPlan
import com.immortal521.colorosiconspatch.data.IconSyncProgress
import com.immortal521.colorosiconspatch.data.InstalledApp
import com.immortal521.colorosiconspatch.data.LogStore
import com.immortal521.colorosiconspatch.data.PackageChangeReceiver
import com.immortal521.colorosiconspatch.data.buildIconSyncPlan
import com.immortal521.colorosiconspatch.data.canReadInstalledApps
import com.immortal521.colorosiconspatch.data.clearInstalledAppCaches
import com.immortal521.colorosiconspatch.data.loadIconIndex
import com.immortal521.colorosiconspatch.data.loadInstalledApps
import com.immortal521.colorosiconspatch.data.sendLauncherRefresh
import com.immortal521.colorosiconspatch.data.syncIconResources
import com.immortal521.colorosiconspatch.ui.navigation.MainNavigationBar
import com.immortal521.colorosiconspatch.ui.onboarding.InitializationFlow
import com.immortal521.colorosiconspatch.ui.screen.AppDetailScreen
import com.immortal521.colorosiconspatch.ui.screen.AppsScreen
import com.immortal521.colorosiconspatch.ui.screen.DownloadSettingsScreen
import com.immortal521.colorosiconspatch.ui.screen.HomeScreen
import com.immortal521.colorosiconspatch.ui.screen.LogScreen
import com.immortal521.colorosiconspatch.ui.screen.ModuleManagementScreen
import com.immortal521.colorosiconspatch.ui.screen.SettingsPage
import com.immortal521.colorosiconspatch.ui.screen.SettingsScreen
import com.immortal521.colorosiconspatch.ui.screen.ThemeSettingsScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

@Composable
fun App() {
    InitializationFlow {
        MainContent()
    }
}

@Serializable
@Parcelize
private sealed interface AppRoute : NavKey, Parcelable {
    @Serializable
    @Parcelize
    data object Main : AppRoute

    @Serializable
    @Parcelize
    data object ThemeSettings : AppRoute

    @Serializable
    @Parcelize
    data object DownloadSettings : AppRoute

    @Serializable
    @Parcelize
    data object ModuleManagement : AppRoute

    @Serializable
    @Parcelize
    data object Logs : AppRoute

    @Serializable
    @Parcelize
    data class AppDetail(val packageName: String) : AppRoute
}

@Composable
private fun MainContent() {
    val backStack = rememberNavBackStack<AppRoute>(AppRoute.Main)

    NavDisplay(
        backStack = backStack,
        effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() }
    ) {
        entry<AppRoute.Main>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            MainPagerScreen(
                onOpenSettingsPage = { page ->
                    when (page) {
                        SettingsPage.THEME -> backStack.add(AppRoute.ThemeSettings)
                        SettingsPage.DOWNLOAD -> backStack.add(AppRoute.DownloadSettings)
                        SettingsPage.ROOT -> backStack.add(AppRoute.ModuleManagement)
                    }
                },
                onOpenApp = { app -> backStack.add(AppRoute.AppDetail(app.packageName)) },
                onOpenLogs = { backStack.add(AppRoute.Logs) }
            )
        }
        entry<AppRoute.ThemeSettings>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            ThemeSettingsScreen(onBack = { backStack.removeLastOrNull() })
        }
        entry<AppRoute.DownloadSettings>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            DownloadSettingsScreen(onBack = { backStack.removeLastOrNull() })
        }
        entry<AppRoute.ModuleManagement>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            ModuleManagementScreen(onBack = { backStack.removeLastOrNull() })
        }
        entry<AppRoute.Logs>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            LogScreen(onBack = { backStack.removeLastOrNull() })
        }
        entry<AppRoute.AppDetail>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
            AppDetailScreen(
                packageName = route.packageName,
                onBack = { backStack.removeLastOrNull() }
            )
        }
    }
}

@Composable
private fun MainPagerScreen(
    onOpenSettingsPage: (SettingsPage) -> Unit,
    onOpenApp: (InstalledApp) -> Unit,
    onOpenLogs: () -> Unit
) {
    val context = LocalContext.current
    val moduleUpdateFailedMessage = stringResource(R.string.module_update_failed)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(initialPage = selectedTab) { 3 }
    val pagerScope = rememberCoroutineScope()
    var installedApps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var iconIndexError by remember { mutableStateOf<String?>(null) }
    var iconIndex by remember { mutableStateOf<IconIndexLoadResult?>(null) }
    var syncPlan by remember { mutableStateOf<IconSyncPlan?>(null) }
    var syncProgress by remember { mutableStateOf<IconSyncProgress?>(null) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var ignoredSyncPlan by remember { mutableStateOf(false) }
    var refreshingApps by remember { mutableStateOf(false) }
    val appSettings by AppSettingsState.settings.collectAsState()
    val canReadApps = remember { canReadInstalledApps(context) }

    suspend fun refreshSyncPlan() {
        if (!canReadApps) {
            installedApps = emptyList()
            iconIndex = null
            syncPlan = null
            iconIndexError = null
            return
        }
        val (index, apps) = coroutineScope {
            val indexDeferred = async(Dispatchers.IO) {
                loadIconIndex(context, appSettings.indexUrl, appSettings.variants)
            }
            val appsDeferred = async(Dispatchers.IO) {
                loadInstalledApps(context)
            }
            val loadedApps = appsDeferred.await()
            installedApps = loadedApps
            val index = indexDeferred.await()
            index to loadedApps
        }
        iconIndexError = index.error
        iconIndex = index
        if (!index.syncAllowed) {
            syncPlan = null
            return
        }
        val adaptedApps = apps.map { app ->
            app.copy(isAdapted = app.isAdapted || app.packageName in index.adaptedPackages)
        }
        installedApps = adaptedApps
        ignoredSyncPlan = false
        syncPlan = withContext(Dispatchers.IO) {
            buildIconSyncPlan(
                adaptedApps.mapTo(mutableSetOf()) { it.packageName },
                index,
                appSettings.monochromeSources,
                adaptedApps.filter { it.hasNativeMonochrome }.mapTo(mutableSetOf()) { it.packageName }
            )
        }
    }

    LaunchedEffect(Unit) {
        refreshSyncPlan()
    }

    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: android.content.Intent) {
                if (intent.action == PackageChangeReceiver.ACTION_PACKAGE_SET_CHANGED) {
                    clearInstalledAppCaches()
                    pagerScope.launch { refreshSyncPlan() }
                }
            }
        }
        context.registerReceiver(
            receiver,
            IntentFilter(PackageChangeReceiver.ACTION_PACKAGE_SET_CHANGED),
            Context.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.currentPage }
            .collect { selectedTab = it }
    }

    BackHandler(enabled = selectedTab != 0) {
        pagerScope.launch { pagerState.animateScrollToPage(0) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            MainNavigationBar(
                selectedTab = selectedTab,
                onTabSelected = { tab ->
                    selectedTab = tab
                    pagerScope.launch { pagerState.animateScrollToPage(tab) }
                }
            )
        }
    ) { innerPadding ->
        val mainContentPadding = PaddingValues(
            bottom = innerPadding.calculateBottomPadding()
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 0.dp)
        ) { page ->
            when (page) {
                0 -> HomeScreen(
                    canReadApps = canReadApps,
                    isRefreshing = refreshingApps,
                    onRefresh = {
                        if (canReadApps && !refreshingApps) {
                            pagerScope.launch {
                                refreshingApps = true
                                try {
                                    refreshSyncPlan()
                                } finally {
                                    refreshingApps = false
                                }
                            }
                        }
                    },
                    contentPadding = mainContentPadding,
                    plan = syncPlan,
                    progress = syncProgress,
                    syncing = syncing,
                    error = syncError,
                    appLabels = installedApps.orEmpty().associate { it.packageName to it.label },
                    ignored = ignoredSyncPlan,
                    onRefreshLauncher = {
                        LogStore.info(context, "Launcher refresh requested")
                        sendLauncherRefresh(context)
                    },
                    onOpenLogs = onOpenLogs,
                    onIgnoreSync = { ignoredSyncPlan = true },
                    onSync = {
                        val apps = installedApps ?: return@HomeScreen
                        val index = iconIndex ?: return@HomeScreen
                        val planToSync = syncPlan ?: return@HomeScreen
                        pagerScope.launch {
                            syncing = true
                            syncError = null
                            LogStore.info(
                                context,
                                "Icon sync started: ${planToSync.totalChanges} changes"
                            )
                            try {
                                withContext(Dispatchers.IO) {
                                    syncIconResources(context, planToSync) {
                                        syncProgress = it
                                    }
                                }
                                syncPlan = withContext(Dispatchers.IO) {
                                    buildIconSyncPlan(
                                        apps.mapTo(mutableSetOf()) { it.packageName },
                                        index,
                                        appSettings.monochromeSources,
                                        apps.filter { it.hasNativeMonochrome }.mapTo(mutableSetOf()) { it.packageName }
                                    )
                                }
                                sendLauncherRefresh(context)
                                LogStore.info(context, "Icon sync completed")
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                syncError = error.message ?: moduleUpdateFailedMessage
                                LogStore.error(context, "Icon sync failed: $syncError")
                            } finally {
                                syncing = false
                            }
                        }
                    }
                )

                1 -> AppsScreen(
                    apps = installedApps,
                    contentPadding = mainContentPadding,
                    isRefreshing = refreshingApps,
                    onRefresh = {
                        if (canReadApps && !refreshingApps) {
                            pagerScope.launch {
                                refreshingApps = true
                                try {
                                    refreshSyncPlan()
                                } finally {
                                    refreshingApps = false
                                }
                            }
                        }
                    },
                    onAppClick = onOpenApp
                )

                2 -> SettingsScreen(
                    contentPadding = mainContentPadding,
                    onOpen = onOpenSettingsPage
                )
            }
        }
    }
}
