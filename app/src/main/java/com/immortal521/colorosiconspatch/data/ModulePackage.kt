package com.immortal521.colorosiconspatch.data

import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile

internal const val ICON_MODULE_ID = "ColorOSIconsPatch"
internal const val MODULE_API = 1
internal const val MAX_MODULE_BYTES = 4 * 1024 * 1024
internal val MODULE_FILES = listOf(
    "module.prop", "customize.sh", "action.sh", "post-fs-data.sh",
    "post-mount.sh", "mount-icons.sh", "service.sh", "boot-completed.sh", "uninstall.sh"
)

fun bundledModuleScriptNames(): List<String> = MODULE_FILES.filter { it.endsWith(".sh") }

internal fun moduleProperties(text: String): Properties = Properties().apply { load(text.reader()) }

data class ModuleVersion(val name: String, val code: Long, val api: Int?)

internal fun moduleVersion(properties: Properties): ModuleVersion? {
    if (properties.getProperty("id") != ICON_MODULE_ID) return null
    val name = properties.getProperty("version")?.takeIf { it.isNotBlank() } ?: return null
    val legacy = properties.getProperty("moduleApi") == null
    val code = properties.getProperty("versionCode")?.toLongOrNull()?.takeIf { it > 0 }
        ?: if (legacy) 0 else return null
    return ModuleVersion(name, code, properties.getProperty("moduleApi")?.toIntOrNull())
}

data class InstalledModule(
    val active: ModuleVersion?,
    val pending: ModuleVersion?,
    val disabled: Boolean,
    val removing: Boolean,
    val rebootRequired: Boolean
) {
    fun needsUpdate(available: ModuleVersion): Boolean = !rebootRequired && !removing &&
            (pending ?: active)?.let { it.api == null || it.code < available.code } ?: true
}

data class ModuleRelease(val version: ModuleVersion, val url: String, val sha256: String)

internal fun validateModuleRelease(release: ModuleRelease) {
    require(release.version.code > 0 && release.version.name.isNotBlank()) { "Invalid module version" }
    require(release.version.api == MODULE_API) { "Module requires a different app version" }
    require(Regex("[a-fA-F0-9]{64}").matches(release.sha256)) { "Invalid module checksum" }
    require(
        Regex("https://github\\.com/ColorIcons/ColorOSIconsPatch/releases/download/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\\.zip").matches(
            release.url
        )
    ) {
        "Unexpected module download URL"
    }
}

internal fun validateModuleArchive(file: File, release: ModuleRelease? = null) {
    release?.let(::validateModuleRelease)
    require(file.length() in 1..MAX_MODULE_BYTES.toLong()) { "Invalid module archive size" }
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    if (release != null) {
        require(digest.digest().joinToString("") { "%02x".format(it) }.equals(release.sha256, true)) {
            "Module checksum mismatch"
        }
    }
    ZipFile(file).use { zip ->
        val entries = zip.entries().asSequence().toList()
        require(entries.size == MODULE_FILES.size && entries.map { it.name }.toSet() == MODULE_FILES.toSet()) {
            "Unexpected or missing module files"
        }
        var total = 0
        for (entry in entries) {
            require(!entry.isDirectory && entry.size in 0..1048576) { "Invalid module entry" }
            zip.getInputStream(entry).use { input ->
                val buffer = ByteArray(8192)
                var size = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    total += count
                    require(size <= 1048576 && total <= MAX_MODULE_BYTES) { "Module contents too large" }
                }
            }
        }
        val props = zip.getInputStream(zip.getEntry("module.prop")).bufferedReader().use {
            moduleProperties(it.readText())
        }
        val version = moduleVersion(props)
        require(version != null && version.api == MODULE_API) { "Invalid module metadata" }
        if (release != null) require(version == release.version) { "Module metadata mismatch" }
        require(props.getProperty("metamodule") !in listOf("true", "1")) { "Unexpected metamodule" }
    }
}
