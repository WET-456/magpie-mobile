package com.magpie.mobile.core

enum class DaemonPhase {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR,
}

enum class RunMode {
    LOCAL,
    REMOTE,
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class DaemonStatus(
    val phase: DaemonPhase = DaemonPhase.STOPPED,
    val gatewayUrl: String = "http://127.0.0.1:3425",
    val webUrl: String = "http://127.0.0.1:3430",
    val webPort: Int = 3430,
    val webKey: String = "",
    val version: String = "",
    val hasBun: Boolean = false,
    val bunVersion: String = "",
    val isRemote: Boolean = false,
    val error: String? = null,
    val startedAtMillis: Long = 0L,
)
