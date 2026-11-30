package dev.modularcore.runtime

import dev.modularcore.api.ModuleApi
import dev.modularcore.api.ModuleDescriptor
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Creates and reads the .mcapp ZIP payload embedded by an exported converter APK.
 * This utility does not build, sign, install, or register an Android application.
 */
object EmbeddedModulePackage {
    private const val MODULE_JSON = "module.json"
    private const val MODULE_APK = "module.apk"
    private const val CHECKSUMS = "checksums.sha256"
    private const val MAX_APK_BYTES = 256L * 1024L * 1024L
    private const val MAX_METADATA_BYTES = 64L * 1024L
    private const val MAX_PACKAGE_BYTES = MAX_APK_BYTES + MAX_METADATA_BYTES * 2L
    private val requiredEntries = setOf(MODULE_JSON, MODULE_APK, CHECKSUMS)
    private val moduleIdPattern = Regex("[A-Za-z0-9_.-]{3,160}")
    private val entryClassPattern =
        Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")

    data class ModuleInfo(
        val descriptor: ModuleDescriptor,
        val entryClass: String,
        val apkSha256: String
    )

    /** Builds a .mcapp ZIP from a verified installed module directory. */
    fun create(moduleDirectory: File, output: File): ModuleInfo {
        require(moduleDirectory.isDirectory) { "Module directory is missing" }
        val manifestFile = File(moduleDirectory, MODULE_JSON)
        val apkFile = File(moduleDirectory, MODULE_APK)
        require(manifestFile.isFile && apkFile.isFile) { "Installed module is incomplete" }
        require(apkFile.length() in 1..MAX_APK_BYTES) { "Module APK size is invalid" }

        val manifestBytes = manifestFile.readBytes()
        require(manifestBytes.size <= MAX_METADATA_BYTES) { "Module manifest is too large" }
        val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
        val descriptor = ModuleDescriptor(
            manifest.getString("id"),
            manifest.getString("version"),
            manifest.getString("displayName"),
            manifest.getInt("hostApiVersion")
        )
        require(descriptor.id.matches(moduleIdPattern)) { "Invalid module ID" }
        require(descriptor.version.isNotBlank() && descriptor.displayName.isNotBlank()) {
            "Module metadata is incomplete"
        }
        require(descriptor.hostApiVersion == ModuleApi.VERSION) { "Incompatible Host API version" }
        val entryClass = manifest.getString("entryClass")
        require(entryClass.matches(entryClassPattern)) { "Invalid module entry class" }

        val apkBytes = apkFile.readBytes()
        val digest = sha256(apkBytes)
        require(manifest.getString("apkSha256").equals(digest, ignoreCase = true)) {
            "Installed module APK checksum mismatch"
        }
        val checksumBytes = "$digest  $MODULE_APK\n".toByteArray(Charsets.UTF_8)
        require(manifestBytes.size + apkBytes.size + checksumBytes.size <= MAX_PACKAGE_BYTES) {
            "Module package is too large"
        }

        output.parentFile?.let { check(it.exists() || it.mkdirs()) { "Unable to create export directory" } }
        val temporary = File(output.parentFile ?: File("."), output.name + ".tmp")
        try {
            ZipOutputStream(FileOutputStream(temporary)).use { zip ->
                putEntry(zip, MODULE_JSON, manifestBytes)
                putEntry(zip, MODULE_APK, apkBytes)
                putEntry(zip, CHECKSUMS, checksumBytes)
            }
            if (output.exists() && !output.delete()) error("Unable to replace existing export")
            check(temporary.renameTo(output)) { "Unable to finalize .mcapp package" }
        } finally {
            temporary.delete()
        }
        return ModuleInfo(descriptor, entryClass, digest)
    }

    /** Verifies and extracts a .mcapp payload into a new destination directory. */
    fun extract(input: File, destination: File): ModuleInfo {
        require(input.isFile && input.length() in 1..MAX_PACKAGE_BYTES) {
            "MCAPP file is missing or too large"
        }
        require(!destination.exists()) { "Destination already exists" }
        destination.parentFile?.let {
            check(it.exists() || it.mkdirs()) { "Unable to create extraction parent" }
        }
        val staging = File(destination.parentFile ?: File("."), destination.name + ".extracting")
        require(!staging.exists()) { "Extraction staging directory already exists" }
        check(staging.mkdirs()) { "Unable to create extraction directory" }
        try {
            val entries = linkedMapOf<String, ByteArray>()
            var total = 0L
            ZipInputStream(FileInputStream(input)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(!entry.isDirectory) { "Directory entries are not allowed" }
                    require(entry.name in requiredEntries) { "Unexpected MCAPP entry: ${entry.name}" }
                    require(!entries.containsKey(entry.name)) { "Duplicate MCAPP entry" }
                    val limit = if (entry.name == MODULE_APK) MAX_APK_BYTES else MAX_METADATA_BYTES
                    val bytes = readBounded(zip, limit)
                    total += bytes.size
                    require(total <= MAX_PACKAGE_BYTES) { "Expanded MCAPP is too large" }
                    entries[entry.name] = bytes
                    zip.closeEntry()
                }
            }
            require(entries.keys == requiredEntries) { "MCAPP is missing required entries" }

            val manifest = JSONObject(String(entries.getValue(MODULE_JSON), Charsets.UTF_8))
            val descriptor = ModuleDescriptor(
                manifest.getString("id"),
                manifest.getString("version"),
                manifest.getString("displayName"),
                manifest.getInt("hostApiVersion")
            )
            require(descriptor.id.matches(moduleIdPattern)) { "Invalid module ID" }
            require(descriptor.hostApiVersion == ModuleApi.VERSION) { "Incompatible Host API version" }
            val entryClass = manifest.getString("entryClass")
            require(entryClass.matches(entryClassPattern)) { "Invalid module entry class" }
            val apkBytes = entries.getValue(MODULE_APK)
            val digest = sha256(apkBytes)
            require(manifest.getString("apkSha256").equals(digest, ignoreCase = true)) {
                "MCAPP module APK checksum mismatch"
            }
            val checksum = String(entries.getValue(CHECKSUMS), Charsets.UTF_8).trim()
            val checksumParts = checksum.split(Regex("\\s+"), limit = 2)
            require(checksumParts.size == 2 &&
                checksumParts[0].equals(digest, ignoreCase = true) &&
                checksumParts[1].removePrefix("*") == MODULE_APK) {
                "MCAPP checksum manifest is invalid"
            }

            File(staging, MODULE_JSON).writeBytes(entries.getValue(MODULE_JSON))
            File(staging, MODULE_APK).writeBytes(apkBytes)
            check(staging.renameTo(destination)) { "Unable to finalize extracted module" }
            return ModuleInfo(descriptor, entryClass, digest)
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw error
        }
    }

    private fun putEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun readBounded(input: ZipInputStream, limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var count = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            count += read
            require(count <= limit) { "MCAPP entry exceeds size limit" }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02X".format(it) }
}
