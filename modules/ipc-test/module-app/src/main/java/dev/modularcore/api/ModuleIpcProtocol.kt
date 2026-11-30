package dev.modularcore.api

/**
 * Stable Messenger/Binder contract shared by the ModularCore host and modules.
 *
 * Keep message IDs and Bundle keys backward compatible within a Host API version.
 */
object ModuleIpcProtocol {
    const val ACTION_BIND = "dev.modularcore.action.BIND_MODULE"
    const val BIND_PERMISSION = "dev.modularcore.app.permission.BIND_MODULE"

    const val MESSAGE_HELLO = 1
    const val MESSAGE_HELLO_RESPONSE = 2
    const val MESSAGE_PING = 3
    const val MESSAGE_PONG = 4
    const val MESSAGE_ERROR = 5

    const val KEY_MODULE_ID = "dev.modularcore.extra.MODULE_ID"
    const val KEY_HOST_API_VERSION = "dev.modularcore.extra.HOST_API_VERSION"
    const val KEY_ERROR_MESSAGE = "dev.modularcore.extra.ERROR_MESSAGE"

    const val HANDSHAKE_TIMEOUT_MILLIS = 10_000L
}
