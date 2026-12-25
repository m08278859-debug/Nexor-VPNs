package com.nexor.vpn

data class WireGuardProfile(
    val id: String,
    val name: String,
    val source: String,
    val configText: String,
    val approvedByUser: Boolean = false,
    val lastVerifiedAt: Long? = null,
    val latencyMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPercent: Double? = null,
    val throughputMbps: Double? = null
) {
    fun toServerNode(now: Long): ServerNode? {
        val verifiedAt = lastVerifiedAt ?: return null
        if (!approvedByUser || now - verifiedAt > 30L * 24L * 60L * 60L * 1000L) return null
        val metrics = NodeMetrics(
            latencyMs = latencyMs,
            jitterMs = jitterMs,
            packetLossPercent = packetLossPercent,
            throughputMbps = throughputMbps
        )
        if (latencyMs == null || jitterMs == null ||
            packetLossPercent == null || throughputMbps == null
        ) return null

        return ServerNode(
            id = id,
            displayName = name,
            countryCode = null,
            countryName = null,
            endpointHost = "not-displayed",
            endpointPort = 0,
            protocol = "WireGuard",
            sourceUrl = source,
            auditGrade = AuditGrade.PASS,
            available = true,
            metrics = metrics
        )
    }
}
