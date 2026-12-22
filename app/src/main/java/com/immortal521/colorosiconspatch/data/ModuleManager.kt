package com.immortal521.colorosiconspatch.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import com.immortal521.colorosiconspatch.R
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MODULE_METADATA_URL =
    "https://api.github.com/repos/ColorIcons/ColorOSIconsPatch/releases?per_page=20"
private val moduleInstallLock = Mutex()

enum class ModuleOperationStatus { SUCCESS, MANUAL_INSTALL_REQUIRED, FAILED }

data class ModuleOperationResult(
    val status: ModuleOperationStatus,
    val message: String,
    val zip: File? = null,
    val uri: Uri? = null
)

fun bundledModuleVersion(context: Context): ModuleVersion =
    context.assets.open("module/module.prop").bufferedReader().use {
        requireNotNull(moduleVersion(moduleProperties(it.readText()))) { "Invalid bundled module" }
    }

/** The same assets are used by the standalone release packager and offline installation. */
suspend fun prepareAndInstallModule(context: Context): ModuleOperationResult =
    installModulePackage(context, allowManual = true) { zip ->
        ZipOutputStream(zip.outputStream().buffered()).use { output ->
            for (name in MODULE_FILES) {
                output.putNextEntry(ZipEntry(name))
                context.assets.open("module/$name").use { it.copyTo(output) }
                output.closeEntry()
            }
        }
        bundledModuleVersion(context)
    }

suspend fun downloadAndInstallModule(context: Context, release: ModuleRelease): ModuleOperationResult =
    installModulePackage(context, allowManual = false) { zip ->
        val installed = inspectInstalledModule(context)
        check(!installed.rebootRequired && !installed.removing) { "Restart before installing another module update" }
        check(installed.active?.api == null || installed.active.code <= release.version.code) {
            "Refusing to downgrade the installed module"
        }
        validateModuleRelease(release)
        moduleConnection(release.url) { connection ->
            connection.inputStream.use { input ->
                zip.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= MAX_MODULE_BYTES) { "Module archive too large" }
                        output.write(buffer, 0, count)
                    }
                }
            }
        }
        validateModuleArchive(zip, release)
        release.version
    }

private suspend fun installModulePackage(
    context: Context,
    allowManual: Boolean,
    prepare: suspend (File) -> ModuleVersion
): ModuleOperationResult = withContext(Dispatchers.IO) {
    moduleInstallLock.withLock {
        var zip: File? = null
        try {
            zip = File.createTempFile("icon-module-", ".zip", context.cacheDir)
            val expected = prepare(zip)
            if (!allowManual && detectRootImplementation() == RootImplementation.APATCH) {
                return@withLock ModuleOperationResult(
                    ModuleOperationStatus.MANUAL_INSTALL_REQUIRED,
                    context.getString(R.string.apatch_module_manual_only)
                )
            }
            val installed = inspectInstalledModule(context)
            check(!installed.rebootRequired && !installed.removing) { "Restart before installing another module update" }
            check(!commandSucceeds("test -f /data/adb/modules/colorosiconspatch/module.prop || test -f /data/adb/modules_update/colorosiconspatch/module.prop")) {
                "Remove the legacy lowercase module in your root manager first; back up icon resources before uninstalling"
            }
            check(installed.active?.api == null || installed.active.code <= expected.code) {
                "Refusing to downgrade the installed module"
            }
            // A second ID would run the legacy startup scripts as well as the new ones.
            when (val implementation = detectRootImplementation()) {
                RootImplementation.APATCH -> {
                    check(allowManual) { context.getString(R.string.apatch_module_manual_only) }
                    val exported = exportModuleZip(zip, context)
                    ModuleOperationResult(
                        ModuleOperationStatus.MANUAL_INSTALL_REQUIRED,
                        context.getString(R.string.apatch_import_module, exported.path),
                        exported,
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exported)
                    )
                }

                RootImplementation.MAGISK, RootImplementation.KERNELSU -> {
                    val command = when (implementation) {
                        RootImplementation.MAGISK -> "magisk --install-module"
                        else -> "ksud module install"
                    }
                    val result = Shell.cmd("$command ${moduleShellQuote(zip.path)}").exec()
                    check(result.isSuccess) {
                        (result.out + result.err).joinToString("\n").ifBlank {
                            context.getString(R.string.module_install_failed)
                        }
                    }
                    val after = inspectInstalledModule(context)
                    check(after.pending == expected || after.active == expected) {
                        context.getString(R.string.module_install_failed)
                    }
                    context.getSharedPreferences("module_install", Context.MODE_PRIVATE).edit()
                        .putInt("boot", bootCount(context)).apply()
                    ModuleOperationResult(
                        ModuleOperationStatus.SUCCESS,
                        context.getString(R.string.module_installed) + "\n" + context.getString(R.string.module_restart_summary)
                    )
                }

                RootImplementation.UNKNOWN -> ModuleOperationResult(
                    ModuleOperationStatus.FAILED, context.getString(R.string.root_manager_missing)
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ModuleOperationResult(
                ModuleOperationStatus.FAILED,
                error.message ?: context.getString(R.string.module_prepare_failed)
            )
        } finally {
            zip?.delete()
        }
    }
}

private fun exportModuleZip(zip: File, context: Context): File {
    val destination =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "$ICON_MODULE_ID.zip")
    val temporary = File(destination.parentFile, "${destination.name}.tmp")
    val result = Shell.cmd(
        "mkdir -p ${moduleShellQuote(destination.parent)} && " +
                "cp ${moduleShellQuote(zip.path)} ${moduleShellQuote(temporary.path)} && " +
                "chmod 0644 ${moduleShellQuote(temporary.path)} && " +
                "mv -f ${moduleShellQuote(temporary.path)} ${moduleShellQuote(destination.path)}"
    ).exec()
    check(result.isSuccess) { "Unable to export module ZIP: ${result.err.joinToString("\n")}" }
    destination.setReadable(true, false)
    return destination
}

private fun bootCount(context: Context): Int =
    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

private fun moduleShellQuote(value: String?): String = "'${requireNotNull(value).replace("'", "'\\''")}'"

suspend fun inspectInstalledModule(context: Context): InstalledModule = withContext(Dispatchers.IO) {
    check(Shell.getShell().isRoot) { context.getString(R.string.root_required) }
    val command = buildString {
        for (base in listOf("modules", "modules_update")) {
            append("echo SECTION_$base; for id in $ICON_MODULE_ID ${ICON_MODULE_ID.lowercase()}; do ")
            append($$"""path="/data/adb/$$base/$id"; """)
            append($$"""if [ -f "$path/module.prop" ]; then cat "$path/module.prop"; echo; """)
            append($$"""[ ! -e "$path/disable" ] || echo disabled=true; """)
            append($$"""[ ! -e "$path/remove" ] || echo removing=true; break; fi; done; """)
        }
        append("true")
    }
    val result = Shell.cmd(command).exec()
    check(result.isSuccess) { "Cannot read module status" }
    val text = result.out.joinToString("\n") + "\n"
    val active =
        moduleProperties(text.substringAfter("SECTION_modules\n", "").substringBefore("SECTION_modules_update"))
    val pending = moduleProperties(text.substringAfter("SECTION_modules_update\n", ""))
    val activeVersion = moduleVersion(active)
    val pendingVersion = moduleVersion(pending)
    val boot = bootCount(context)
    val installedBoot = context.getSharedPreferences("module_install", Context.MODE_PRIVATE).getInt("boot", -2)
    InstalledModule(
        activeVersion, pendingVersion,
        active.getProperty("disabled") == "true",
        active.getProperty("removing") == "true" || pending.getProperty("removing") == "true",
        if (pendingVersion != null && activeVersion?.code == pendingVersion.code) false
        else pendingVersion != null || (boot >= 0 && boot == installedBoot)
    )
}

suspend fun checkModuleRelease(): ModuleRelease = withContext(Dispatchers.IO) {
    val releases = moduleConnection(
        MODULE_METADATA_URL, mapOf(
            "Accept" to "application/vnd.github+json",
            "User-Agent" to "ColorOSIconsPatch"
        )
    ) { connection ->
        connection.inputStream.use { input ->
            val bytes = input.readNBytes(262145)
            check(bytes.size <= 262144) { "Module release list too large" }
            org.json.JSONArray(bytes.toString(Charsets.UTF_8))
        }
    }
    (0 until releases.length()).asSequence()
        .mapNotNull { index ->
            val release = releases.getJSONObject(index)
            val assets = release.optJSONArray("assets") ?: return@mapNotNull null
            val metadataAsset = (0 until assets.length()).asSequence()
                .map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name") == "module.json" }
                ?: return@mapNotNull null
            val metadataUrl = metadataAsset.optString("browser_download_url")
                .takeIf { it.startsWith("https://github.com/ColorIcons/ColorOSIconsPatch/releases/download/") }
                ?: return@mapNotNull null
            runCatching {
                val metadata = moduleConnection(metadataUrl) { connection ->
                    connection.inputStream.bufferedReader().use { it.readText() }
                }
                val json = JSONObject(metadata)
                ModuleRelease(
                    ModuleVersion(json.getString("version"), json.getLong("versionCode"), json.getInt("moduleApi")),
                    json.getString("downloadUrl"), json.getString("sha256")
                ).also(::validateModuleRelease)
            }.getOrNull()
        }
        .maxByOrNull { it.version.code }
        ?: error("No compatible module release found")
}

private fun <T> moduleConnection(
    url: String,
    headers: Map<String, String> = emptyMap(),
    block: (HttpURLConnection) -> T
): T {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15000
    connection.readTimeout = 30000
    headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
    try {
        check(connection.responseCode == 200) { "Module server: HTTP ${connection.responseCode}" }
        check(connection.url.protocol == "https") { "Insecure module redirect" }
        return block(connection)
    } finally {
        connection.disconnect()
    }
}
