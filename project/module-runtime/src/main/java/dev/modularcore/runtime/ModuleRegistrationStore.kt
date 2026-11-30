package dev.modularcore.runtime

import android.content.Context
import org.json.JSONObject

/**
 * Persists the host's verified external-module registration records.
 *
 * This store is metadata only: installed packages are re-validated against
 * PackageManager on every scan and are never trusted solely because a record
 * exists here.
 */
internal class ModuleRegistrationStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    data class Record(
        val registeredAtMillis: Long,
        val lastSeenAtMillis: Long
    )

    @Synchronized
    fun record(moduleId: String, signerSha256: String): Record {
        val now = System.currentTimeMillis()
        val previous = read(moduleId)
        val registeredAt = if (
            previous != null &&
            preferences.getString(moduleId, null)
                ?.let { runCatching { JSONObject(it).optString(KEY_SIGNER) }.getOrNull() } == signerSha256
        ) {
            previous.registeredAtMillis
        } else {
            now
        }
        val result = Record(registeredAt, now)
        val value = JSONObject()
            .put(KEY_SIGNER, signerSha256)
            .put(KEY_REGISTERED_AT, result.registeredAtMillis)
            .put(KEY_LAST_SEEN_AT, result.lastSeenAtMillis)
            .toString()
        check(preferences.edit().putString(moduleId, value).commit()) {
            "Unable to persist module registration"
        }
        return result
    }

    @Synchronized
    fun retainOnly(activeModuleIds: Set<String>) {
        val staleKeys = preferences.all.keys.filter { it !in activeModuleIds }
        if (staleKeys.isEmpty()) return
        val editor = preferences.edit()
        staleKeys.forEach(editor::remove)
        check(editor.commit()) { "Unable to clean stale module registrations" }
    }

    private fun read(moduleId: String): Record? {
        val raw = preferences.getString(moduleId, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val registeredAt = json.getLong(KEY_REGISTERED_AT)
            val lastSeenAt = json.getLong(KEY_LAST_SEEN_AT)
            require(registeredAt > 0L && lastSeenAt >= registeredAt)
            Record(registeredAt, lastSeenAt)
        }.getOrNull()
    }

    private companion object {
        const val PREFERENCES_NAME = "external_module_registry_v1"
        const val KEY_SIGNER = "signerSha256"
        const val KEY_REGISTERED_AT = "registeredAtMillis"
        const val KEY_LAST_SEEN_AT = "lastSeenAtMillis"
    }
}
