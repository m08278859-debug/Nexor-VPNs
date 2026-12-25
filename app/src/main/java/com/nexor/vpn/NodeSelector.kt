package com.nexor.vpn

object NodeSelector {
    /**
     * Automatic selection is limited to available PASS nodes.
     * REVIEW and BLOCK nodes are never selected automatically.
     */
    fun choose(nodes: List<ServerNode>, profile: ModeProfile): ServerNode? =
        nodes.asSequence()
            .filter {
                it.available &&
                    it.auditGrade == AuditGrade.PASS &&
                    it.metrics.latencyMs != null &&
                    it.metrics.jitterMs != null &&
                    it.metrics.packetLossPercent != null &&
                    it.metrics.throughputMbps != null
            }
            .maxByOrNull { score(it.metrics, profile) }

    fun score(metrics: NodeMetrics, profile: ModeProfile): Double {
        val latency = metrics.latencyMs?.let {
            (100.0 - it.coerceAtLeast(0) / 4.0).coerceIn(0.0, 100.0)
        } ?: 0.0
        val jitter = metrics.jitterMs?.let {
            (100.0 - it.coerceAtLeast(0) / 2.0).coerceIn(0.0, 100.0)
        } ?: 0.0
        val loss = metrics.packetLossPercent?.let {
            (100.0 - it.coerceIn(0.0, 100.0) * 5.0).coerceIn(0.0, 100.0)
        } ?: 0.0
        val stability = (jitter * 0.45 + loss * 0.55).coerceIn(0.0, 100.0)
        val speed = metrics.throughputMbps?.let {
            (it.coerceAtLeast(0.0)).coerceIn(0.0, 100.0)
        } ?: 0.0
        return latency * profile.latencyWeight +
            stability * profile.stabilityWeight +
            speed * profile.speedWeight
    }
}
