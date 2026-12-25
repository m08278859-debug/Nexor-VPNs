package com.nexor.vpn

data class NodeMetrics(
    val latencyMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPercent: Double? = null,
    val throughputMbps: Double? = null
)

enum class AuditGrade { PASS, REVIEW, BLOCK }

/**
 * Metadata for a candidate endpoint. A GitHub download does not make a node trusted.
 */
data class ServerNode(
    val id: String,
    val displayName: String,
    val countryCode: String?,
    val countryName: String?,
    val endpointHost: String,
    val endpointPort: Int,
    val protocol: String,
    val sourceUrl: String,
    val auditGrade: AuditGrade,
    val available: Boolean,
    val metrics: NodeMetrics = NodeMetrics()
)
