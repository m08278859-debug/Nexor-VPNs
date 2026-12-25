package com.nexor.vpn

data class AuditEvidence(
    val sourceUsesHttps: Boolean,
    val endpointIsValid: Boolean,
    val protocolProvidesEncryption: Boolean,
    val transportSecurityVerified: Boolean,
    val sourceIntegrityVerified: Boolean,
    val operatorIdentityVerified: Boolean,
    val configurationIsFresh: Boolean
)

data class AuditResult(val grade: AuditGrade, val reasons: List<String>)

/**
 * Conservative metadata-level audit. This is not a penetration test and
 * cannot prove that a third-party VPN operator is honest.
 */
object ConfigAudit {
    fun evaluate(evidence: AuditEvidence): AuditResult {
        val blockingReasons = buildList {
            if (!evidence.sourceUsesHttps) add("Источник не использует HTTPS.")
            if (!evidence.endpointIsValid) add("Адрес или порт узла некорректен.")
            if (!evidence.protocolProvidesEncryption) add("Не подтверждено шифрование протокола.")
            if (!evidence.transportSecurityVerified) add("Не подтверждены параметры защиты транспорта.")
        }
        if (blockingReasons.isNotEmpty()) return AuditResult(AuditGrade.BLOCK, blockingReasons)

        val reviewReasons = buildList {
            if (!evidence.sourceIntegrityVerified) add("Целостность источника ещё не подтверждена.")
            if (!evidence.operatorIdentityVerified) add("Оператор сервера не прошёл проверку личности.")
            if (!evidence.configurationIsFresh) add("Актуальность конфигурации не подтверждена.")
        }
        return if (reviewReasons.isEmpty()) {
            AuditResult(AuditGrade.PASS, listOf("Технические проверки выполнены; честность оператора этим не гарантируется."))
        } else {
            AuditResult(AuditGrade.REVIEW, reviewReasons)
        }
    }
}
