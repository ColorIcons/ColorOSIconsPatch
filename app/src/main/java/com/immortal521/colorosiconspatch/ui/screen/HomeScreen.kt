package com.immortal521.colorosiconspatch.ui.screen

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.immortal521.colorosiconspatch.R
import com.immortal521.colorosiconspatch.data.CheckStatus
import com.immortal521.colorosiconspatch.data.IconSyncPlan
import com.immortal521.colorosiconspatch.data.IconSyncProgress
import com.immortal521.colorosiconspatch.data.RootImplementation
import com.immortal521.colorosiconspatch.data.checkModule
import com.immortal521.colorosiconspatch.data.checkRoot
import com.immortal521.colorosiconspatch.data.loadEnvironmentCheck
import com.immortal521.colorosiconspatch.data.xposedServiceAvailability
import com.immortal521.colorosiconspatch.ui.component.material.LocalListItemShapes
import com.immortal521.colorosiconspatch.ui.component.material.SegmentedColumn

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    canReadApps: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(),
    plan: IconSyncPlan? = null,
    progress: IconSyncProgress? = null,
    syncing: Boolean = false,
    error: String? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    appLabels: Map<String, String> = emptyMap(),
    ignored: Boolean = false,
    onIgnoreSync: () -> Unit = {},
    onSync: () -> Unit = {},
    onRefreshLauncher: () -> Unit = {},
    onOpenLogs: () -> Unit = {}
) {
    var showRefreshConfirmation by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var environment by remember { mutableStateOf(loadEnvironmentCheck(context)) }
    LaunchedEffect(Unit) {
        environment = environment.copy(
            root = CheckStatus.CHECKING,
            rootAccess = CheckStatus.CHECKING,
            module = CheckStatus.CHECKING
        )
        checkRoot(context)
        checkModule(context)
        environment = loadEnvironmentCheck(context)
    }
    val xposedAvailable by xposedServiceAvailability.collectAsState(false)
    val xposedStatus = if (xposedAvailable) {
        CheckStatus.PASSED
    } else {
        environment.xposed
    }
    val androidVersion =
        stringResource(R.string.android_version, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)
    val securityPatch =
        Build.VERSION.SECURITY_PATCH.ifBlank { stringResource(R.string.unknown_value) }
    val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
    val kernelVersion = System.getProperty("os.version") ?: stringResource(R.string.unknown_value)

    MainScreenScaffold(
        title = stringResource(R.string.app_name),
        contentPadding = contentPadding,
        modifier = modifier,
        scrollable = false,
        actions = {
            IconButton(onClick = { showRefreshConfirmation = true }) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.refresh_launcher)
                )
            }
        }
    ) { contentModifier ->
        val pullToRefreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            modifier = contentModifier,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    isRefreshing = isRefreshing,
                    state = pullToRefreshState
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
            RootStatusCard(
                implementation = environment.implementation,
                root = environment.root,
                rootAccess = environment.rootAccess,
                module = environment.module,
                xposed = xposedStatus,
                rootVersion = environment.rootVersion
            )

            if (canReadApps && !ignored && (plan == null || plan.totalChanges > 0 || syncing || error != null)) {
                IconSyncCard(
                    plan = plan,
                    progress = progress,
                    syncing = syncing,
                    error = error,
                    appLabels = appLabels,
                    onIgnore = onIgnoreSync,
                    onSync = onSync
                )
            }

            SystemInfoCard(
                androidVersion = androidVersion,
                securityPatch = securityPatch,
                deviceModel = deviceModel,
                kernelVersion = kernelVersion
            )
            SegmentedColumn(content = listOf({
                SegmentedListItem(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenLogs,
                    shapes = LocalListItemShapes.current
                        ?: ListItemDefaults.segmentedShapes(0, 1),
                    colors = homeListItemColors(),
                    leadingContent = {
                        Icon(Icons.Rounded.Description, contentDescription = null)
                    },
                    content = { Text(stringResource(R.string.logs)) },
                    supportingContent = { Text(stringResource(R.string.logs_summary)) },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null
                        )
                    }
                )
            }))
            }
        }
    }

    if (showRefreshConfirmation) {
        AlertDialog(
            onDismissRequest = { showRefreshConfirmation = false },
            title = { Text(stringResource(R.string.refresh_icons_title)) },
            text = { Text(stringResource(R.string.refresh_launcher_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        showRefreshConfirmation = false
                        onRefreshLauncher()
                    }
                ) {
                    Text(stringResource(R.string.refresh))
                }
            },
            dismissButton = {
                Button(onClick = { showRefreshConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun RootStatusCard(
    implementation: RootImplementation,
    root: CheckStatus,
    rootAccess: CheckStatus,
    module: CheckStatus,
    xposed: CheckStatus,
    rootVersion: String
) {
    val ready = root == CheckStatus.PASSED &&
            module == CheckStatus.PASSED &&
            xposed == CheckStatus.PASSED
    val checking = root == CheckStatus.UNKNOWN ||
            module == CheckStatus.UNKNOWN ||
            xposed == CheckStatus.UNKNOWN ||
            root == CheckStatus.CHECKING ||
            module == CheckStatus.CHECKING ||
            xposed == CheckStatus.CHECKING
    val containerColor = when {
        ready -> MaterialTheme.colorScheme.secondaryContainer
        checking -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = MaterialTheme.colorScheme.contentColorFor(containerColor)
    val icon = when {
        ready -> Icons.Rounded.CheckCircle
        checking -> Icons.Rounded.Warning
        else -> Icons.Rounded.Block
    }
    val title = when {
        ready -> stringResource(R.string.environment_ready)
        checking -> stringResource(R.string.environment_checking)
        else -> stringResource(R.string.environment_not_ready)
    }
    val rootVersionText = rootVersion.ifBlank { stringResource(R.string.unknown_value) }
    val rootStatusText = when {
        root == CheckStatus.CHECKING || rootAccess == CheckStatus.CHECKING ->
            stringResource(R.string.environment_checking)

        rootAccess != CheckStatus.PASSED -> stringResource(
            R.string.root_unavailable_summary,
            stringResource(R.string.root_permission)
        )

        root != CheckStatus.PASSED -> stringResource(R.string.root_manager_missing)
        else -> stringResource(
            R.string.root_manager_version,
            implementation.displayName,
            rootVersionText
        )
    }
    val moduleStatusText = stringResource(
        when (module) {
            CheckStatus.PASSED -> R.string.module_enabled
            CheckStatus.CHECKING, CheckStatus.UNKNOWN -> R.string.checking
            else -> R.string.module_not_enabled
        }
    )
    val lsposedText = when (xposed) {
        CheckStatus.PASSED -> stringResource(R.string.lsposed_active)
        CheckStatus.UNKNOWN, CheckStatus.CHECKING -> stringResource(R.string.environment_checking)
        else -> stringResource(R.string.lsposed_unavailable)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                Icon(icon, contentDescription = title)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    rootStatusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (root == CheckStatus.FAILED) MaterialTheme.colorScheme.error else contentColor
                )
                Text(moduleStatusText, style = MaterialTheme.typography.bodyMedium)
                Text(
                    lsposedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (xposed == CheckStatus.PASSED) contentColor else MaterialTheme.colorScheme.error
                )
            }
            StatusPill(
                text = stringResource(if (ready) R.string.status_ready else R.string.status_needs_action),
                color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun IconSyncCard(
    plan: IconSyncPlan?,
    progress: IconSyncProgress?,
    syncing: Boolean,
    error: String?,
    appLabels: Map<String, String>,
    onIgnore: () -> Unit,
    onSync: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.contentColorFor(
                MaterialTheme.colorScheme.tertiaryContainer
            )
        ),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            when {
                syncing && progress != null -> {
                    Text(
                        stringResource(R.string.updating_icons),
                        style = MaterialTheme.typography.titleMediumEmphasized
                    )
                    Text(
                        progress.currentApp?.let { appLabels[it] ?: it }
                            ?: stringResource(R.string.preparing),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Box(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                        progress.currentFile?.let {
                            Text(
                                displayIconFileName(it),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (progress.totalApps == 0) 1f else {
                                progress.completedApps.toFloat() / progress.totalApps
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        stringResource(
                            R.string.app_progress,
                            progress.completedApps,
                            progress.totalApps
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                plan == null -> Text(stringResource(R.string.checking_icon_changes))
                else -> {
                    Text(
                        stringResource(R.string.icon_changes_found, plan.affectedApps),
                        style = MaterialTheme.typography.titleMediumEmphasized
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChangeCount(Icons.Rounded.CloudDownload, stringResource(R.string.files_to_download), plan.updates.size.toString(), Modifier.weight(1f))
                        ChangeCount(Icons.Rounded.Delete, stringResource(R.string.files_to_remove), plan.staleFiles.size.toString(), Modifier.weight(1f))
                        ChangeCount(Icons.Rounded.Storage, stringResource(R.string.download_size), formatBytes(plan.totalBytes), Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onIgnore,
                            enabled = !syncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.ignore), maxLines = 1)
                        }
                        Button(
                            onClick = onSync,
                            enabled = !syncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.download_update), maxLines = 1)
                        }
                    }
                }
            }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ChangeCount(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1)
    }
}

private fun displayIconFileName(value: String): String {
    val decoded = Regex("#U([0-9a-fA-F]{4,6})").replace(value) {
        it.groupValues[1].toIntOrNull(16)?.let { code -> String(Character.toChars(code)) } ?: it.value
    }
    if (decoded.length <= 32) return decoded
    return decoded.take(16) + "…" + decoded.takeLast(15)
}

@Composable
private fun SystemInfoCard(
    androidVersion: String,
    securityPatch: String,
    deviceModel: String,
    kernelVersion: String
) {
    SegmentedColumn(
        modifier = Modifier.fillMaxWidth(),
        content = listOf(
            {
                InfoListItem(
                    Icons.Filled.Android,
                    stringResource(R.string.android_label),
                    androidVersion
                )
            },
            {
                InfoListItem(
                    Icons.Filled.Security,
                    stringResource(R.string.security_patch),
                    securityPatch
                )
            },
            {
                InfoListItem(
                    Icons.Filled.Smartphone,
                    stringResource(R.string.device_model),
                    deviceModel
                )
            },
            {
                InfoListItem(
                    Icons.Filled.DeveloperBoard,
                    stringResource(R.string.kernel_label),
                    kernelVersion
                )
            }
        )
    )
}

@Composable
private fun InfoListItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    content: String
) {
    SegmentedListItem(
        onClick = {},
        shapes = LocalListItemShapes.current ?: ListItemDefaults.segmentedShapes(0, 1),
        colors = homeListItemColors(),
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        content = { Text(label) },
        supportingContent = { Text(content) },
        verticalAlignment = Alignment.CenterVertically
    )
}

@Composable
private fun homeListItemColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceBright,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
    supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun StatusPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> stringResource(R.string.bytes, bytes)
    bytes < 1024 * 1024 -> stringResource(R.string.kilobytes, bytes / 1024f)
    else -> stringResource(R.string.megabytes, bytes / (1024f * 1024f))
}
