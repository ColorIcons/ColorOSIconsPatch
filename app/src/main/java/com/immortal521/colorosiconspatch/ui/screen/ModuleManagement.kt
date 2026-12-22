package com.immortal521.colorosiconspatch.ui.screen

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.immortal521.colorosiconspatch.R
import com.immortal521.colorosiconspatch.data.InstalledModule
import com.immortal521.colorosiconspatch.data.ModuleOperationStatus
import com.immortal521.colorosiconspatch.data.ModuleRelease
import com.immortal521.colorosiconspatch.data.ModuleOperationResult
import com.immortal521.colorosiconspatch.data.bundledModuleVersion
import com.immortal521.colorosiconspatch.data.checkModuleRelease
import com.immortal521.colorosiconspatch.data.downloadAndInstallModule
import com.immortal521.colorosiconspatch.data.inspectInstalledModule
import com.immortal521.colorosiconspatch.data.prepareAndInstallModule
import com.immortal521.colorosiconspatch.ui.component.material.LocalListItemShapes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ModuleManagement() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bundled = remember { bundledModuleVersion(context) }
    var installed by remember { mutableStateOf<InstalledModule?>(null) }
    var release by remember { mutableStateOf<ModuleRelease?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRemote by remember { mutableStateOf<Boolean?>(null) }
    var manualImport by remember { mutableStateOf<ModuleOperationResult?>(null) }

    fun refresh(remote: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val current = inspectInstalledModule(context)
                installed = current
                if (remote) {
                    release = null
                    if (current.disabled || current.removing || current.rebootRequired) {
                        message = when {
                            current.disabled -> context.getString(R.string.module_not_enabled)
                            current.removing -> context.getString(R.string.module_removing)
                            else -> context.getString(R.string.module_restart_summary)
                        }
                    } else {
                        val available = checkModuleRelease()
                        if (current.needsUpdate(available.version)) {
                            release = available
                            message = context.getString(R.string.module_available, available.version.name)
                        } else {
                            message = context.getString(R.string.update_up_to_date)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message ?: context.getString(R.string.module_install_failed)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh(false) }

    SegmentedListItem(
        modifier = Modifier.fillMaxWidth(),
        onClick = { refresh(true) },
        shapes = LocalListItemShapes.current ?: ListItemDefaults.segmentedShapes(0, 1),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
            supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        leadingContent = { Icon(Icons.Filled.SystemUpdate, null) },
        content = { Text(stringResource(R.string.module_management)) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.module_versions, installed?.active?.name ?: "—", bundled.name))
                val state = installed
                when {
                    state?.rebootRequired == true -> Text(stringResource(R.string.module_restart_summary))
                    state?.removing == true -> Text(stringResource(R.string.module_removing))
                    state?.disabled == true -> Text(stringResource(R.string.module_not_enabled))
                    state?.active?.api == null && state?.active != null -> Text(stringResource(R.string.module_legacy))
                    state != null && state.active == null -> Text(stringResource(R.string.module_not_installed))
                }
                message?.let { Text(it) }
                if (busy) CircularProgressIndicator()
                if (state != null && !state.rebootRequired && !state.removing && !state.disabled) {
                    Button(onClick = { confirmRemote = false }, enabled = !busy) {
                        Text(stringResource(R.string.module_install_bundled))
                    }
                }
                TextButton(onClick = { refresh(true) }, enabled = !busy) {
                    Text(stringResource(R.string.module_check_update))
                }
                val available = release
                if (available != null && state?.needsUpdate(available.version) == true) {
                    Button(
                        onClick = { confirmRemote = true },
                        enabled = !busy && !state.disabled && !state.rebootRequired && !state.removing
                    ) {
                        Text(stringResource(R.string.module_available, available.version.name))
                    }
                }
            }
        }
    )

    manualImport?.let { result ->
        AlertDialog(
            onDismissRequest = { manualImport = null },
            title = { Text(stringResource(R.string.module_management)) },
            text = { Text(result.message) },
            dismissButton = {
                TextButton(onClick = { manualImport = null }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    manualImport = null
                    result.uri?.let { uri ->
                        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/zip")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            clipData = android.content.ClipData.newRawUri("module", uri)
                        })
                    }
                }) { Text(stringResource(R.string.open)) }
            }
        )
    }

    val remote = confirmRemote
    if (remote != null) {
        AlertDialog(
            onDismissRequest = { confirmRemote = null },
            title = { Text(stringResource(R.string.module_management)) },
            text = { Text(stringResource(R.string.module_install_confirm)) },
            dismissButton = {
                TextButton(onClick = { confirmRemote = null }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    val selected = release
                    confirmRemote = null
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                val result = if (remote && selected != null) {
                                    downloadAndInstallModule(context, selected)
                                } else {
                                    prepareAndInstallModule(context)
                                }
                                message = result.message
                                release = null
                                if (result.status == ModuleOperationStatus.MANUAL_INSTALL_REQUIRED) {
                                    manualImport = result
                                }
                                if (result.status == ModuleOperationStatus.SUCCESS) {
                                    installed = inspectInstalledModule(context)
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                message = error.message ?: context.getString(R.string.module_install_failed)
                            } finally {
                                busy = false
                            }
                        }
                    }
                }) { Text(stringResource(R.string.update)) }
            }
        )
    }
}
