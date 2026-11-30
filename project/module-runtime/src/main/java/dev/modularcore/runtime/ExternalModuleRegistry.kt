package dev.modularcore.runtime

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dev.modularcore.api.ModuleApi
import java.security.MessageDigest

/**
 * Discovers and verifies installed external modules.
 *
 * Persisted registration data is informational only. Every scan validates
 * the live package metadata and signing identity again before returning it.
 */
data class RegisteredModule(
    val moduleId: String,
    val packageName: String,
    val displayName: String,
    val version: String,
    val hostApiVersion: Int,
    val signerSha256: String,
    val registeredAtMillis: Long,
    val lastSeenAtMillis: Long,
    val applicationInfo: ApplicationInfo
)

class ExternalModuleRegistry(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val registrationStore = ModuleRegistrationStore(appContext)

    /**
     * Returns only currently installed modules that pass all live checks.
     * Stale registration records are removed after a successful package scan.
     */
    @Synchronized
    fun scan(): List<RegisteredModule> {
        val applications = installedApplications()
        val modules = applications.mapNotNull { application ->
            runCatching { validate(application) }.getOrNull()
        }.sortedBy { it.displayName.lowercase() }

        registrationStore.retainOnly(modules.map { it.moduleId }.toSet())
        return modules
    }

    @Synchronized
    fun validatePackage(packageName: String): RegisteredModule? {
        if (packageName == appContext.packageName) return null
        val application = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            }
        }.getOrNull() ?: return null
        return runCatching { validate(application) }.getOrNull()
    }

    private fun validate(application: ApplicationInfo): RegisteredModule? {
        val packageName = application.packageName
        if (packageName == appContext.packageName) return null

        val metadata = application.metaData ?: return null
        if (!metadata.getBoolean(META_MARKER, false)) return null

        val moduleId = metadata.getString(META_ID)?.trim().orEmpty()
        val displayName = metadata.getString(META_NAME)?.trim().orEmpty()
        val version = metadata.getString(META_VERSION)?.trim().orEmpty()
        val hostApiVersion = metadata.getInt(META_HOST_API, -1)

        require(moduleId.matches(MODULE_ID_PATTERN)) { "Invalid module ID" }
        require(moduleId == packageName) { "Module ID does not match APK package name" }
        require(displayName.isNotBlank()) { "Module display name is missing" }
        require(version.isNotBlank()) { "Module version is missing" }
        require(hostApiVersion == ModuleApi.VERSION) { "Incompatible Host API version" }

        val packageInfo = packageInfoWithSigning(packageName)
        require(version == packageInfo.versionName) {
            "Module version does not match APK versionName"
        }

        val signatureResult = packageManager.checkSignatures(appContext.packageName, packageName)
        require(signatureResult == PackageManager.SIGNATURE_MATCH) {
            "Module signing identity does not match ModularCore"
        }

        val signerSha256 = signerSha256(packageInfo)
        require(signerSha256.isNotBlank()) { "Module signing certificate is unavailable" }
        val registration = registrationStore.record(moduleId, signerSha256)

        return RegisteredModule(
            moduleId = moduleId,
            packageName = packageName,
            displayName = displayName,
            version = version,
            hostApiVersion = hostApiVersion,
            signerSha256 = signerSha256,
            registeredAtMillis = registration.registeredAtMillis,
            lastSeenAtMillis = registration.lastSeenAtMillis,
            applicationInfo = application
        )
    }

    private fun installedApplications(): List<ApplicationInfo> {
        return if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getInstalledApplications(
                PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        }
    }

    private fun signerSha256(packageInfo: PackageInfo): String {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        } ?: emptyArray()

        return signatures
            .map { signature ->
                MessageDigest.getInstance("SHA-256")
                    .digest(signature.toByteArray())
                    .joinToString("") { byte -> "%02X".format(byte) }
            }
            .sorted()
            .joinToString(",")
    }

    private fun packageInfoWithSigning(packageName: String): PackageInfo {
        return if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(signingFlags().toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, signingFlags())
        }
    }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    companion object {
        const val META_MARKER = "dev.modularcore.EXTERNAL_MODULE"
        const val META_ID = "dev.modularcore.MODULE_ID"
        const val META_NAME = "dev.modularcore.MODULE_NAME"
        const val META_VERSION = "dev.modularcore.MODULE_VERSION"
        const val META_HOST_API = "dev.modularcore.HOST_API_VERSION"

        private val MODULE_ID_PATTERN = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
    }
}
