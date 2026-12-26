package com.tsubasa.android.vpn

import org.json.JSONObject

data class EnginePathStat(
    val id: Int,
    val active: Boolean,
    val minRttMs: Int?,
    val lossPercent: Double?,
    val rateBps: Long?,
)

/** Snapshot returned by Engine.stats(); downRateBps is filled by the service. */
data class EngineStats(
    val latencyMs: Int? = null,
    val minRttMs: Int? = null,
    val lossPercent: Double? = null,
    val activePaths: Int? = null,
    val totalPaths: Int? = null,
    val btlBwBps: Long? = null,
    val windowHi: Int? = null,
    val secured: Boolean? = null,
    val bytesDown: Long? = null,
    val bytesUp: Long? = null,
    val delivered: Long? = null,
    val recovered: Long? = null,
    val sent: Long? = null,
    val maxWire: Int? = null,
    val jitterMs: Int? = null,
    val paths: List<EnginePathStat> = emptyList(),
    val downRateBps: Long? = null,
    val upRateBps: Long? = null,
) {
    companion object {
        fun fromJson(raw: String): EngineStats? = runCatching {
            val obj = JSONObject(raw)
            if (!obj.has("latencyMs") && !obj.has("bytesDown")) return@runCatching null
            val paths = obj.optJSONArray("paths")?.let { array ->
                (0 until array.length()).mapNotNull { i ->
                    val p = array.optJSONObject(i) ?: return@mapNotNull null
                    EnginePathStat(
                        id = p.optInt("id", i),
                        active = p.optBoolean("active", false),
                        minRttMs = p.optInt("minRttMs", 0).takeIf { it > 0 },
                        lossPercent = p.optDouble("lossPercent", Double.NaN).takeIf { !it.isNaN() },
                        rateBps = p.optLong("rateBps", -1L).takeIf { it >= 0 },
                    )
                }
            }.orEmpty()
            EngineStats(
                latencyMs = obj.optInt("latencyMs", 0).takeIf { it > 0 },
                minRttMs = obj.optInt("minRttMs", 0).takeIf { it > 0 },
                lossPercent = obj.optDouble("lossPercent", Double.NaN).takeIf { !it.isNaN() },
                activePaths = obj.optInt("activePaths", -1).takeIf { it >= 0 },
                totalPaths = obj.optInt("totalPaths", -1).takeIf { it >= 0 },
                btlBwBps = obj.optLong("btlBwBps", -1L).takeIf { it >= 0 },
                windowHi = obj.optInt("windowHi", -1).takeIf { it > 0 },
                secured = if (obj.has("secured")) obj.optBoolean("secured") else null,
                bytesDown = obj.optLong("bytesDown", -1L).takeIf { it >= 0 },
                bytesUp = obj.optLong("bytesUp", -1L).takeIf { it >= 0 },
                delivered = obj.optLong("delivered", -1L).takeIf { it >= 0 },
                recovered = obj.optLong("recovered", -1L).takeIf { it >= 0 },
                sent = obj.optLong("sent", -1L).takeIf { it >= 0 },
                maxWire = obj.optInt("maxWire", -1).takeIf { it > 0 },
                jitterMs = obj.optInt("jitterMs", -1).takeIf { it >= 0 },
                paths = paths,
            )
        }.getOrNull()
    }
}
