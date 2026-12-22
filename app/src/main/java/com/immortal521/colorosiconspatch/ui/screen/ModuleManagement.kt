package com.immortal521.colorosiconspatch.ui.screen

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.immortal521.colorosiconspatch.R
import com.immortal521.colorosiconspatch.data.InstalledModule
import com.immortal521.colorosiconspatch.data.bundledModuleScriptNames
import com.immortal521.colorosiconspatch.data.ModuleOperationResult
import com.immortal521.colorosiconspatch.data.ModuleOperationStatus
import com.immortal521.colorosiconspatch.data.ModuleRelease
import com.immortal521.colorosiconspatch.data.bundledModuleVersion
import com.immortal521.colorosiconspatch.data.checkModuleRelease
import com.immortal521.colorosiconspatch.data.downloadAndInstallModule
import com.immortal521.colorosiconspatch.data.inspectInstalledModule
import com.immortal521.colorosiconspatch.data.prepareAndInstallModule
import com.immortal521.colorosiconspatch.ui.component.material.LocalListItemShapes
import com.immortal521.colorosiconspatch.ui.component.material.SegmentedColumn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ModuleManagement(onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = LocalListItemShapes.current ?: ListItemDefaults.segmentedShapes(0, 1),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
            supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        leadingContent = { Icon(Icons.Filled.SystemUpdate, stringResource(R.string.module_management)) },
        content = { Text(stringResource(R.string.module_management)) },
        supportingContent = { Text(stringResource(R.string.module_management_summary)) },
        trailingContent = {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        },
        verticalAlignment = Alignment.CenterVertically
    )
}

@Composable
internal fun ModuleManagementScreen(
    modifier: Modifier = Modifier,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bundled = remember { bundledModuleVersion(context) }
    var installed by remember { mutableStateOf<InstalledModule?>(null) }
    var release by remember { mutableStateOf<ModuleRelease?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRemote by remember { mutableStateOf<Boolean?>(null) }
    var manualImport by remember { mutableStateOf<ModuleOperationResult?>(null) }
    var selectedScript by remember { mutableStateOf<Pair<String, String>?>(null) }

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
                        } else message = context.getString(R.string.update_up_to_date)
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

    SettingsPageScaffold(stringResource(R.string.module_management), modifier, padding, onBack) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.module_versions, installed?.active?.name ?: "—", bundled.name),
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { confirmRemote = false },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp),
                    contentPadding = ButtonDefaults.ContentPadding
                ) {
                    Text(
                        stringResource(R.string.module_install_bundled),
                    )
                }
                Button(
                    onClick = { if (release != null) confirmRemote = true else refresh(true) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp),
                    contentPadding = ButtonDefaults.ContentPadding
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null)
                    Text(
                        stringResource(if (release == null) R.string.module_check_update else R.string.module_available_short),
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            message?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) CircularProgressIndicator()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                bundledModuleScriptNames().forEachIndexed { index, file ->
                    SegmentedListItem(
                        onClick = {
                            selectedScript = file to context.assets.open("module/$file")
                                .bufferedReader().use { it.readText() }
                        },
                        shapes = LocalListItemShapes.current
                            ?: ListItemDefaults.segmentedShapes(index, bundledModuleScriptNames().size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceBright,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
                            supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        leadingContent = { Icon(Icons.Filled.Code, contentDescription = null) },
                        content = { Text(file) }
                    )
                }
            }
        }
    }

    selectedScript?.let { (name, content) ->
        AlertDialog(
            onDismissRequest = { selectedScript = null },
            title = { Text(name) },
            text = {
                Text(
                    content,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    fontFamily = FontFamily.Monospace
                )
            },
            confirmButton = {
                TextButton(onClick = { selectedScript = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    manualImport?.let { result ->
        AlertDialog(
            onDismissRequest = { manualImport = null },
            title = { Text(stringResource(R.string.module_management)) },
            text = { Text(result.message) },
            dismissButton = { TextButton(onClick = { manualImport = null }) { Text(stringResource(R.string.cancel)) } },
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

    confirmRemote?.let { remote ->
        AlertDialog(
            onDismissRequest = { confirmRemote = null },
            title = { Text(stringResource(R.string.module_management)) },
            text = { Text(stringResource(R.string.module_install_confirm)) },
            dismissButton = { TextButton(onClick = { confirmRemote = null }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    val selected = release
                    confirmRemote = null
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                val result = if (remote && selected != null) downloadAndInstallModule(context, selected)
                                else prepareAndInstallModule(context)
                                message = result.message
                                release = null
                                if (result.status == ModuleOperationStatus.MANUAL_INSTALL_REQUIRED) manualImport = result
                                if (result.status == ModuleOperationStatus.SUCCESS) installed = inspectInstalledModule(context)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                message = error.message ?: context.getString(R.string.module_install_failed)
                            } finally { busy = false }
                        }
                    }
                }) { Text(stringResource(if (remote) R.string.update else R.string.module_install_bundled)) }
            }
        )
    }
}
