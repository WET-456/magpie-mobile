package com.magpie.mobile.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---- /api/context & /api/context/session ----

@Serializable
data class ContextResponse(
    val days: Int = 0,
    val agents: List<ContextAgent> = emptyList(),
    val sessions: List<ContextSession> = emptyList(),
)

@Serializable
data class ContextSession(
    val agent: String = "",
    val key: String = "",
    val title: String = "",
    val model: String = "",
    val first: String = "",
    val last: String = "",
    val requests: Int = 0,
    val peak: Int = 0,
    val window: Int = 0,
    val compacts: Int = 0,
    val latest: PromptInfo? = null,
    val latestId: Long = 0,
    val points: List<ContextPoint> = emptyList(),
)

@Serializable
data class ContextPoint(
    val id: Long = 0,
    val time: String = "",
    val tokens: Int = 0,
    val window: Int = 0,
    val cache: Int = 0,
    @SerialName("cache_unknown") val cacheUnknown: Boolean = false,
)

@Serializable
data class ContextTag(
    val key: String = "",
    val tone: String = "",
    val value: Double = 0.0,
)

@Serializable
data class ContextScore(
    val key: String = "",
    val points: Double = 0.0,
    val most: Double = 0.0,
)

@Serializable
data class ContextAgent(
    val agent: String = "",
    val requests: Int = 0,
    val sessions: Int = 0,
    val errors: Int = 0,
    val calls: Int = 0,
    val median: Int = 0,
    val p90: Int = 0,
    val baseline: Int = 0,
    val window: Int = 0,
    val cache: Double = 0.0,
    val growth: Int = 0,
    val peakFill: Double = 0.0,
    val compacts: Int = 0,
    val shares: Map<String, Double> = emptyMap(),
    val mcp: Int = 0,
    val score: Int = 0,
    val scores: List<ContextScore> = emptyList(),
    val tags: List<ContextTag> = emptyList(),
    val models: List<String> = emptyList(),
    val latestId: Long = 0,
    val latestTime: String = "",
    val clients: List<String> = emptyList(),
)

@Serializable
data class ContextSessionResponse(
    val session: ContextSession? = null,
)

/** Wire prompt item alias matching `gateway.PromptItem`. */
typealias ContextItem = PromptItem
