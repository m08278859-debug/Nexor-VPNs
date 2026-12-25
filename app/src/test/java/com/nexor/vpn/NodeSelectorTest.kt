package com.nexor.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NodeSelectorTest {
    private fun node(id: String, grade: AuditGrade) = ServerNode(
        id = id, displayName = id, countryCode = "DE", countryName = "Germany",
        endpointHost = "vpn.example.test", endpointPort = 51820, protocol = "WireGuard",
        sourceUrl = "https://github.com/example/config", auditGrade = grade, available = true,
        metrics = NodeMetrics(latencyMs = 35, jitterMs = 5, packetLossPercent = 0.0, throughputMbps = 50.0)
    )
    @Test fun reviewNodeIsNeverAutoSelected() {
        assertNull(NodeSelector.choose(listOf(node("review", AuditGrade.REVIEW)), ModeProfile.UNIVERSAL))
    }
    @Test fun blockedNodeIsNeverAutoSelected() {
        assertNull(NodeSelector.choose(listOf(node("blocked", AuditGrade.BLOCK)), ModeProfile.UNIVERSAL))
    }
    @Test fun passNodeCanBeSelected() {
        assertEquals("pass", NodeSelector.choose(listOf(node("pass", AuditGrade.PASS)), ModeProfile.UNIVERSAL)?.id)
    }
    @Test fun nodeWithoutCompleteMeasurementsIsNotSelected() {
        val incomplete = node("incomplete", AuditGrade.PASS).copy(
            metrics = NodeMetrics(latencyMs = 30)
        )
        assertNull(NodeSelector.choose(listOf(incomplete), ModeProfile.UNIVERSAL))
    }
}
